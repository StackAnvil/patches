package net.pistonmaster.stackanvil.replay.fabric;

import com.sun.management.OperatingSystemMXBean;
import com.viaversion.viaversion.libs.gson.Gson;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.pistonmaster.stackanvil.replay.PrivateFiles;

/**
 * Private per-second client performance observations: frame intervals, process CPU, heap and GC.
 * Reads only timers and JVM counters. Does not change rendering, input, or world state.
 */
public final class PerformanceAudit {
    private static final Gson JSON = new Gson();
    private static final long SECOND = 1_000_000_000L;
    private static final int MAX_ROWS = 3_600;
    private static final OperatingSystemMXBean OS =
            (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private static final MemoryMXBean MEMORY = ManagementFactory.getMemoryMXBean();
    private static final long started = System.nanoTime();
    private static long[] intervals = new long[512];
    private static int count;
    private static long previousFrame;
    private static long windowStart;
    private static long windowCpu;
    private static long windowGcCount;
    private static long windowGcMillis;
    private static int rows;
    private static boolean failed;
    private static BufferedWriter output;

    private PerformanceAudit() { }

    /** Called once per client frame on the render thread. */
    public static void frame() {
        if (failed || rows >= MAX_ROWS) return;
        long now = System.nanoTime();
        if (previousFrame == 0) {
            previousFrame = now;
            resetWindow(now);
            return;
        }
        if (count == intervals.length) intervals = Arrays.copyOf(intervals, count * 2);
        intervals[count++] = now - previousFrame;
        previousFrame = now;
        if (now - windowStart >= SECOND) flush(now);
    }

    private static void resetWindow(long now) {
        windowStart = now;
        windowCpu = OS.getProcessCpuTime();
        long[] gc = gcTotals();
        windowGcCount = gc[0];
        windowGcMillis = gc[1];
        count = 0;
    }

    private static long[] gcTotals() {
        long collections = 0;
        long millis = 0;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            collections += Math.max(0, bean.getCollectionCount());
            millis += Math.max(0, bean.getCollectionTime());
        }
        return new long[] {collections, millis};
    }

    private static double millis(long nanos) {
        return Math.round(nanos / 1_000D) / 1_000D;
    }

    private static void flush(long now) {
        try {
            if (output == null) {
                Path directory = Path.of(Files.readString(Path.of("stackanvil-replay-directory.txt")).trim());
                output = new BufferedWriter(new OutputStreamWriter(
                        PrivateFiles.newOutputStream(directory.resolve("performance-audit.jsonl")), StandardCharsets.UTF_8));
                Runtime.getRuntime().addShutdownHook(new Thread(PerformanceAudit::close, "performance-audit-close"));
            }
            long[] sorted = Arrays.copyOf(intervals, count);
            Arrays.sort(sorted);
            long total = 0;
            int over50 = 0;
            for (long interval : sorted) {
                total += interval;
                if (interval > 50_000_000L) over50++;
            }
            long elapsed = now - windowStart;
            long cpu = OS.getProcessCpuTime();
            long[] gc = gcTotals();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("epochMillis", System.currentTimeMillis());
            row.put("elapsedSeconds", millis(now - started) / 1_000D);
            row.put("frames", count);
            row.put("fps", Math.round(count * 10D * SECOND / elapsed) / 10D);
            row.put("meanMs", millis(total / Math.max(1, count)));
            row.put("p50Ms", millis(percentile(sorted, 0.50)));
            row.put("p95Ms", millis(percentile(sorted, 0.95)));
            row.put("p99Ms", millis(percentile(sorted, 0.99)));
            row.put("maxMs", millis(count == 0 ? 0 : sorted[count - 1]));
            row.put("framesOver50Ms", over50);
            row.put("cpuCores", Math.round((cpu - windowCpu) * 100D / elapsed) / 100D);
            row.put("heapUsedMb", MEMORY.getHeapMemoryUsage().getUsed() >> 20);
            row.put("heapCommittedMb", MEMORY.getHeapMemoryUsage().getCommitted() >> 20);
            row.put("gcCount", gc[0] - windowGcCount);
            row.put("gcMillis", gc[1] - windowGcMillis);
            output.write(JSON.toJson(row));
            output.newLine();
            output.flush();
            rows++;
            resetWindow(now);
        } catch (IOException | RuntimeException error) {
            failed = true;
            System.err.println("StackAnvil performance audit stopped: " + error);
        }
    }

    private static long percentile(long[] sorted, double fraction) {
        if (sorted.length == 0) return 0;
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(fraction * sorted.length) - 1)];
    }

    private static synchronized void close() {
        try {
            if (output != null) output.close();
        } catch (IOException ignored) {
        }
    }
}
