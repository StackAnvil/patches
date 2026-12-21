package net.pistonmaster.stackanvil.replay;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SubChunkPacketPayload_SubChunkRequestResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Keeps recorded payload order while pacing subchunk replies against the local client's requests. */
final class ScenePlayback {
    // Cold native clients can take more than 15 seconds to initialize their first matching requests.
    private static final long REQUEST_TIMEOUT = TimeUnit.SECONDS.toNanos(45);
    private static final long BATCH_GRACE = TimeUnit.MILLISECONDS.toNanos(100);
    private record Position(int dimension, int x, int y, int z) { }
    private record Frame(PacketJournal.Entry entry, Set<Position> subchunks, Set<Position> nonAir) { }
    static final class RequestTimeout extends IllegalStateException {
        RequestTimeout() { super("Timed out waiting for matching local subchunk requests"); }
    }

    private final List<Frame> frames;
    private final Set<Position> requested = new HashSet<>();
    private final long started, origin;
    private int cursor;
    private long delayed, waitingSince = -1, eligibleSince = -1, frozenTime;

    ScenePlayback(List<PacketJournal.Entry> scene, long now, long origin) {
        if (scene.isEmpty()) throw new IllegalArgumentException("Empty replay scene");
        frames = new ArrayList<>(scene.size());
        for (var entry : scene) frames.add(entry.id() == 174 ? subchunks(entry) : new Frame(entry, Set.of(), Set.of()));
        this.origin = origin;
        started = now;
    }

    /**
     * The scene clock starts when the recording client answered the resource pack stack. Packets after the stack wait
     * for that answer, so starting at the stack itself would replay the recording client's own pack loading time
     * before every later packet.
     */
    static long origin(List<PacketJournal.Entry> entries, PacketJournal.Entry stack) {
        for (var entry : entries)
            if (!entry.clientbound() && entry.id() == 8 && entry.nanos() >= stack.nanos()) return entry.nanos();
        return stack.nanos();
    }

    /** The caller has already consumed the SubChunkRequest packet ID. */
    void request(ByteBuf input) {
        ByteBuf body = input.duplicate();
        int dimension = BedrockTypes.VAR_INT.readPrimitive(body);
        int count = count(body);
        List<BlockPosition> offsets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) offsets.add(BedrockTypes.SUB_CHUNK_OFFSET.read(body));
        int x = body.readIntLE(), y = body.readIntLE(), z = body.readIntLE();
        if (body.isReadable()) throw new IllegalArgumentException("Unexpected subchunk request fields");
        for (var offset : offsets) requested.add(new Position(dimension, Math.addExact(x, offset.x()), Math.addExact(y, offset.y()), Math.addExact(z, offset.z())));
        if (requested.size() > 262_144) throw new IllegalArgumentException("Too many outstanding local subchunk requests");
    }

    boolean advance(long now, Consumer<byte[]> output) {
        if (waitingSince >= 0) {
            if (!canRelease(frames.get(cursor), now)) {
                if (eligibleSince < 0 && now - waitingSince >= REQUEST_TIMEOUT) throw new RequestTimeout();
                return false;
            }
            delayed = now - started - frozenTime;
            waitingSince = -1;
        }
        long elapsed = now - started - delayed;
        while (cursor < frames.size()) {
            Frame frame = frames.get(cursor);
            long due = Math.max(0, frame.entry().nanos() - origin);
            if (due > elapsed) break;
            if (!canRelease(frame, now)) {
                waitingSince = now;
                frozenTime = due;
                return false;
            }
            eligibleSince = -1;
            // The recording can contain replies to native retries. A Java client
            // can accept the first reply without repeating that request. Retain
            // request history for this world so duplicate replies keep their order.
            // A new scene or dimension invalidates requests made for the previous world.
            if (frame.entry().id() == 11 || frame.entry().id() == 61) requested.clear();
            output.accept(frame.entry().payload());
            cursor++;
        }
        return cursor == frames.size();
    }

    private boolean canRelease(Frame frame, long now) {
        if (requested.containsAll(frame.subchunks())) return true;
        // A recorded batch can straddle two local request ticks. Give late requests time
        // to arrive, but still permit clients to omit entries, including known air.
        if (eligibleSince < 0) {
            if (!frame.nonAir().isEmpty() && frame.nonAir().stream().noneMatch(requested::contains)) return false;
            eligibleSince = now;
        }
        return now - eligibleSince >= BATCH_GRACE;
    }

    private static int count(ByteBuf body) {
        int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(body);
        if (count < 0 || count > 8192) throw new IllegalArgumentException("Unbounded subchunk entries");
        return count;
    }

    private static Frame subchunks(PacketJournal.Entry entry) {
        ByteBuf body = Unpooled.wrappedBuffer(entry.payload());
        try {
            Types.VAR_INT.readPrimitive(body);
            boolean cached = body.readBoolean();
            int dimension = BedrockTypes.VAR_INT.readPrimitive(body);
            int x = body.readIntLE(), y = body.readIntLE(), z = body.readIntLE();
            int count = count(body);
            Set<Position> positions = new HashSet<>();
            Set<Position> nonAir = new HashSet<>();
            for (int i = 0; i < count; i++) {
                BlockPosition offset = BedrockTypes.SUB_CHUNK_OFFSET.read(body);
                int result = body.readUnsignedByte();
                Position position = new Position(dimension, Math.addExact(x, offset.x()), Math.addExact(y, offset.y()), Math.addExact(z, offset.z()));
                positions.add(position);
                if (result != SubChunkPacketPayload_SubChunkRequestResult.SuccessAllAir.getValue()) nonAir.add(position);
                if (body.readBoolean()) BedrockTypes.BYTE_ARRAY.read(body);
                // Preserve malformed but readable rows for client-side recovery tests.
                for (int map = 0; map < 2; map++) {
                    body.readByte(); // height map type
                    if (!body.readBoolean()) continue;
                    for (int row = 0; row < 16; row++) {
                        int width = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(body);
                        if (width < 0 || width > body.readableBytes()) throw new IllegalArgumentException("Invalid height map row length");
                        body.skipBytes(width);
                    }
                }
                if (body.readBoolean()) {
                    if (!cached) throw new IllegalArgumentException("Subchunk blob while caching is disabled");
                    body.readLongLE();
                }
            }
            if (body.isReadable()) throw new IllegalArgumentException("Unexpected subchunk reply fields");
            return new Frame(entry, Set.copyOf(positions), Set.copyOf(nonAir));
        } finally { body.release(); }
    }
}
