package net.pistonmaster.stackanvil.replay.fabric;

import com.viaversion.viaversion.libs.gson.Gson;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.pistonmaster.stackanvil.replay.PrivateFiles;

/**
 * Private join observations on the packet journal clock: each change of the open screen, the loading overlay and the
 * client's level-load stage, and the first Java packet of each type in each direction.
 * Packet times alone cannot show when the client finished its resource reload or closed the loading screen.
 * Reads client state only.
 */
public final class JoinTimeline {
    private static final Gson JSON = new Gson();
    private static final long WINDOW_NANOS = 120_000_000_000L;
    private static final int MAX_ROWS = 512;
    private static volatile long journalStart;
    private static volatile Path file;
    private static String screen;
    private static String overlay;
    private static String levelLoad;
    private static int rows;
    private static final Set<String> packetsSeen = ConcurrentHashMap.newKeySet();
    private static boolean failed;

    private JoinTimeline() { }

    /** Starts the timeline at the journal's time origin. */
    static void journalStarted(long startNanos, Path directory) {
        journalStart = startNanos;
        file = directory.resolve("join-timeline.jsonl");
    }

    /** Called once per client frame on the render thread. */
    public static synchronized void frame(Object minecraft) {
        Path target = file;
        if (target == null || failed || rows >= MAX_ROWS) return;
        long elapsed = System.nanoTime() - journalStart;
        if (elapsed > WINDOW_NANOS) return;
        try {
            Object gui = minecraft.getClass().getField("gui").get(minecraft);
            String currentScreen = name(gui.getClass().getMethod("screen").invoke(gui));
            String currentOverlay = name(gui.getClass().getMethod("overlay").invoke(gui));
            if (rows == 0 || !Objects.equals(currentScreen, screen)) write(target, elapsed, "screen", currentScreen);
            if (rows == 0 || !Objects.equals(currentOverlay, overlay)) write(target, elapsed, "overlay", currentOverlay);
            String currentLevelLoad = levelLoadState(minecraft);
            if (!Objects.equals(currentLevelLoad, levelLoad)) write(target, elapsed, "levelLoad", currentLevelLoad);
            screen = currentScreen;
            overlay = currentOverlay;
            levelLoad = currentLevelLoad;
        } catch (Exception error) {
            failed = true;
        }
    }

    /** Records the first Java packet of each type and direction. Called on network and client threads. */
    public static void javaPacket(String direction, Object packet) {
        Path target = file;
        if (target == null || packet == null) return;
        long elapsed = System.nanoTime() - journalStart;
        if (elapsed > WINDOW_NANOS || !packetsSeen.add(direction + packet.getClass().getName())) return;
        synchronized (JoinTimeline.class) {
            if (failed || rows >= MAX_ROWS) return;
            try {
                write(target, elapsed, direction, packet.getClass().getSimpleName());
            } catch (Exception error) {
                failed = true;
            }
        }
    }

    /** The client's level-load stage: waiting for the server, waiting for the player's section, or ready. */
    private static String levelLoadState(Object minecraft) {
        try {
            Object connection = minecraft.getClass().getMethod("getConnection").invoke(minecraft);
            if (connection == null) return null;
            Field trackerField = connection.getClass().getDeclaredField("levelLoadTracker");
            trackerField.setAccessible(true);
            Object tracker = trackerField.get(connection);
            if (tracker == null) return null;
            Field stateField = tracker.getClass().getDeclaredField("clientState");
            stateField.setAccessible(true);
            Object state = stateField.get(tracker);
            return state == null ? null : state.getClass().getSimpleName();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // Screen and overlay changes stay useful when this client's tracker differs.
            return "unavailable";
        }
    }

    private static String name(Object value) {
        return value == null ? null : value.getClass().getName();
    }

    private static void write(Path target, long elapsed, String kind, String value) throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("journalMs", elapsed / 1_000_000D);
        // Wall time lines rows up with profiler samples.
        row.put("epochMillis", System.currentTimeMillis());
        row.put("kind", kind);
        row.put("value", value);
        PrivateFiles.append(target, (JSON.toJson(row) + "\n").getBytes(StandardCharsets.UTF_8));
        rows++;
    }
}
