package net.pistonmaster.stackanvil.replay;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class NetworkDelaySelfTest {
    public static void main(String[] args) throws InterruptedException {
        // Without loss every packet keeps the fixed one-way latency.
        var steady = new NetworkDelay(75, 0, 1);
        for (int i = 0; i < 100; i++) require(steady.holdNanos(i * 50_000_000L) == 75_000_000L);

        // With loss a held packet arrives one retransmission late, and the packets behind it wait in order.
        var lossy = new NetworkDelay(75, 20, 1);
        long retransmitted = 75_000_000L + 2 * 75_000_000L + NetworkDelay.RETRANSMIT_TIMEOUT_MS * 1_000_000L;
        long previous = Long.MIN_VALUE;
        int lost = 0, blocked = 0;
        for (int i = 0; i < 1000; i++) {
            long sent = i * 10_000_000L;
            long hold = lossy.holdNanos(sent);
            require(hold >= 75_000_000L && hold <= retransmitted);
            if (hold == retransmitted) lost++;
            else if (hold > 75_000_000L) blocked++;
            require(sent + hold >= previous);
            previous = sent + hold;
        }
        require(lost > 150 && lost < 250 && blocked > 0);

        // The same seed loses the same packets, so repeated recordings are comparable.
        var first = new NetworkDelay(40, 10, 7);
        var second = new NetworkDelay(40, 10, 7);
        for (int i = 0; i < 200; i++) require(first.holdNanos(i * 1_000_000L) == second.holdNanos(i * 1_000_000L));

        // Packets held behind a lost packet share its delivery time but still arrive in send order.
        var executor = Executors.newSingleThreadScheduledExecutor();
        try {
            var lane = new NetworkDelay(5, 30, 3);
            List<Integer> delivered = new ArrayList<>();
            var done = new CountDownLatch(400);
            for (int i = 0; i < 400; i++) {
                final int index = i;
                lane.send(executor, () -> { delivered.add(index); done.countDown(); });
                if (i % 20 == 0) Thread.sleep(1);
            }
            require(done.await(30, TimeUnit.SECONDS));
            for (int i = 0; i < 400; i++) require(delivered.get(i) == i);
        } finally { executor.shutdownNow(); }

        require(!new NetworkDelay(0, 0, 1).active() && new NetworkDelay(0, 5, 1).active());
        System.out.println("PASS ordered latency, lossy retransmission delay, in-order delivery, and repeatable loss draws");
    }

    private static void require(boolean condition) { if (!condition) throw new AssertionError(); }
}
