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

/** Reads the current protocol's subchunk requests and replies for the shared replay clock. */
final class ScenePlayback extends ReplayTimeline {
    ScenePlayback(List<PacketJournal.Entry> scene, long now, long origin) {
        super(scene, now, origin, ScenePlayback::subchunks);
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
        for (var offset : offsets) request(new Position(dimension, Math.addExact(x, offset.x()), Math.addExact(y, offset.y()), Math.addExact(z, offset.z())));
    }

    private static int count(ByteBuf body) {
        int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(body);
        if (count < 0 || count > 8192) throw new IllegalArgumentException("Unbounded subchunk entries");
        return count;
    }

    private static Batch subchunks(PacketJournal.Entry entry) {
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
            return new Batch(positions, nonAir);
        } finally { body.release(); }
    }
}
