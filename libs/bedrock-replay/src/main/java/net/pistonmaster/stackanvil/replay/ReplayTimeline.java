package net.pistonmaster.stackanvil.replay;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

/** Keeps recorded payload order while pacing subchunk replies against the local client's requests. */
public class ReplayTimeline {
    // Cold native clients can take more than 15 seconds to initialize their first matching requests.
    private static final long REQUEST_TIMEOUT = TimeUnit.SECONDS.toNanos(45);
    private static final long BATCH_GRACE = TimeUnit.MILLISECONDS.toNanos(100);
    public record Position(int dimension, int x, int y, int z) { }
    private record Frame(PacketJournal.Entry entry, Set<Position> subchunks, Set<Position> nonAir) { }
    public static final class RequestTimeout extends IllegalStateException {
        RequestTimeout() { super("Timed out waiting for matching local subchunk requests"); }
    }

    private final List<Frame> frames;
    private final Set<Position> requested = new HashSet<>();
    private final long started, origin;
    private int cursor;
    private long delayed, waitingSince = -1, eligibleSince = -1, frozenTime;

    /** An in-memory playback point. It belongs to this timeline and can be restored repeatedly. */
    public final class Checkpoint {
        private final ReplayTimeline owner = ReplayTimeline.this;
        private final int index = cursor;
        private final Set<Position> requests = Set.copyOf(requested);
        private final long elapsed;
        private final long waiting;
        private final long eligible;
        private final long frozen = frozenTime;

        private Checkpoint(long now) {
            elapsed = now - started - delayed;
            waiting = waitingSince < 0 ? -1 : now - waitingSince;
            eligible = eligibleSince < 0 ? -1 : now - eligibleSince;
        }
    }

    public Checkpoint checkpoint(long now) {
        return new Checkpoint(now);
    }

    /** Restore the cursor and outstanding requests without counting the time spent away. */
    public void restore(Checkpoint point, long now) {
        if (point.owner != this) throw new IllegalArgumentException("Checkpoint belongs to another replay");
        cursor = point.index;
        requested.clear();
        requested.addAll(point.requests);
        delayed = now - started - point.elapsed;
        waitingSince = point.waiting < 0 ? -1 : now - point.waiting;
        eligibleSince = point.eligible < 0 ? -1 : now - point.eligible;
        frozenTime = point.frozen;
    }

    /** Positions in one reply. Only non-air positions need a matching client request. */
    public record Batch(Set<Position> positions, Set<Position> nonAir) {
        public Batch {
            positions = Set.copyOf(positions);
            nonAir = Set.copyOf(nonAir);
            if (!positions.containsAll(nonAir)) throw new IllegalArgumentException("Unknown non-air position");
        }
    }

    /** Play recorded packets on their original clock without client request gating. */
    public ReplayTimeline(List<PacketJournal.Entry> scene, long now, long origin) {
        this(scene, now, origin, entry -> new Batch(Set.of(), Set.of()));
    }

    public ReplayTimeline(List<PacketJournal.Entry> scene, long now, long origin,
                          Function<PacketJournal.Entry, Batch> subchunks) {
        if (scene.isEmpty()) throw new IllegalArgumentException("Empty replay scene");
        frames = new ArrayList<>(scene.size());
        for (var entry : scene) {
            if (entry.id() == 174) {
                Batch batch = subchunks.apply(entry);
                frames.add(new Frame(entry, batch.positions(), batch.nonAir()));
            } else {
                frames.add(new Frame(entry, Set.of(), Set.of()));
            }
        }
        this.origin = origin;
        started = now;
    }

    /**
     * The scene clock starts when the recording client answered the resource pack stack. Packets after the stack wait
     * for that answer, so starting at the stack itself would replay the recording client's own pack loading time
     * before every later packet.
     */
    public static long origin(List<PacketJournal.Entry> entries, PacketJournal.Entry stack) {
        for (var entry : entries)
            if (!entry.clientbound() && entry.id() == 8 && entry.nanos() >= stack.nanos()) return entry.nanos();
        return stack.nanos();
    }

    public void request(Position position) {
        requested.add(position);
        if (requested.size() > 262_144) throw new IllegalArgumentException("Too many outstanding local subchunk requests");
    }

    /** Emit each due packet once. Return true when the scene ends. All times are in nanoseconds. */
    public boolean advance(long now, Consumer<byte[]> output) {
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
}
