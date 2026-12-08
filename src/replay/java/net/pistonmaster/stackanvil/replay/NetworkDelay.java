package net.pistonmaster.stackanvil.replay;

import java.util.ArrayDeque;
import java.util.SplittableRandom;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Emulates one direction of a slow, lossy network in front of a reliable ordered channel.
 *
 * <p>NetherNet carries game packets on a reliable ordered SCTP channel, so a lost datagram is never dropped from the
 * game stream. The sender retransmits it, and every later packet waits for it. A lost packet therefore arrives one
 * retransmission later: a round trip to miss its acknowledgement plus a fixed timeout. Packets behind it arrive
 * together when it does. The loss draw uses a fixed seed, so a repeated recording loses the same packet indexes.</p>
 */
public final class NetworkDelay {
    /** The added retransmission timeout on top of the round trip. This is an emulation choice, not a native value. */
    public static final long RETRANSMIT_TIMEOUT_MS = 200;

    private final long latencyNanos;
    private final int lossPercent;
    private final SplittableRandom random;
    private long lastDeliveryNanos = Long.MIN_VALUE;
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();

    private record Pending(long dueNanos, Runnable delivery) {}

    public NetworkDelay(long latencyMs, int lossPercent, long seed) {
        if (latencyMs < 0 || latencyMs > 1000) throw new IllegalArgumentException("Latency must be 0 to 1000 ms");
        if (lossPercent < 0 || lossPercent > 50) throw new IllegalArgumentException("Loss must be 0 to 50 percent");
        this.latencyNanos = latencyMs * 1_000_000L;
        this.lossPercent = lossPercent;
        this.random = new SplittableRandom(seed);
    }

    /** True when packets must be held; otherwise the caller forwards them at once. */
    public boolean active() {
        return latencyNanos > 0 || lossPercent > 0;
    }

    /**
     * Runs {@code delivery} on {@code executor} after the emulated hold. Deliveries run in call order, also when a
     * blocked packet shares its delivery time with the lost packet ahead of it. The executor must be single-threaded.
     */
    public void send(ScheduledExecutorService executor, Runnable delivery) {
        boolean first;
        synchronized (this) {
            long now = System.nanoTime();
            pending.add(new Pending(now + holdNanos(now), delivery));
            first = pending.size() == 1;
        }
        if (first) drain(executor);
    }

    private void drain(ScheduledExecutorService executor) {
        // Hand ready packets to the executor under the lock, so concurrent drains keep the queue order.
        synchronized (this) {
            for (Pending next; (next = pending.peek()) != null; ) {
                long wait = next.dueNanos() - System.nanoTime();
                if (wait > 0) {
                    executor.schedule(() -> drain(executor), wait, TimeUnit.NANOSECONDS);
                    return;
                }
                pending.poll();
                executor.execute(next.delivery());
            }
        }
    }

    /** Nanoseconds to hold a packet sent at {@code nowNanos}, keeping packets in their send order. */
    public synchronized long holdNanos(long nowNanos) {
        long delay = latencyNanos;
        if (lossPercent > 0 && random.nextInt(100) < lossPercent)
            delay += 2 * latencyNanos + RETRANSMIT_TIMEOUT_MS * 1_000_000L;
        long delivery = nowNanos + delay;
        if (lastDeliveryNanos != Long.MIN_VALUE && delivery < lastDeliveryNanos) delivery = lastDeliveryNanos;
        lastDeliveryNanos = delivery;
        return delivery - nowNanos;
    }
}
