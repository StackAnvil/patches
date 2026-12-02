package net.pistonmaster.stackanvil.foundry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FoundryCliTest {

    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final Path JAVA = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java");
    private static final String ID_TEXT = "2b5f0d8e-8f3c-4a43-9c55-0c9f4a1f2d11";
    private static final UUID ID = UUID.fromString(ID_TEXT);
    private static final FoundryServer SERVER = new FoundryServer(ID, "Friends", 19140, "1.26.60.6", List.of());
    private static final List<FoundryServer> LISTED = List.of(
            new FoundryServer(ID, "Friends", 19140, "1.26.60.6", List.of("Poisonous Potato Add-On")),
            new FoundryServer(UUID.fromString("7d2e3c44-5a1b-4c3d-8e9f-001122334455"), "New", 19150, null, List.of())
    );
    private static final String LIST_JSON = """
            [{"id":"2b5f0d8e-8f3c-4a43-9c55-0c9f4a1f2d11","name":"Friends","port":19140,"version":"1.26.60.6","public":false,
              "addons":[{"id":"0b4c6ad1-1b6c-4f7e-9d0e-1f7f3f0d2a10","name":"Poisonous Potato Add-On"}]},
             {"id":"7d2e3c44-5a1b-4c3d-8e9f-001122334455","name":"New","port":19150,"version":null,"public":false,"addons":[]}]
            """;
    private static final String LOCKED = "Bedrock Foundry is already using this data directory. Close its other window or CLI process.";
    private static final String BEFORE_READY_FAILURE = "Install BDS before starting this server";
    private static final String STARTED_LOG = "[INFO] Server started.";

    @TempDir
    Path directory;

    @Test
    void locatesAQuotedExecutablePathCopiedFromAFileBrowser() throws IOException {
        final Path executable = this.executableInPath();
        final String copied = "  \"" + executable + "\"  ";

        assertEquals(executable, FoundryCli.parseExecutablePath(copied));
        assertEquals(Optional.of(executable), FoundryCli.locate(copied, null, null, WINDOWS));
    }

    @Test
    void invalidSavedPathAllowsExecutableSetupAndReplacement() throws IOException {
        final Path executable = this.executableInPath();
        final String invalid = "invalid\u0000executable";

        assertThrows(InvalidPathException.class, () -> FoundryCli.parseExecutablePath(invalid));
        assertThrows(InvalidPathException.class, () -> FoundryCli.parseExecutablePath("\"" + executable));
        assertEquals(Optional.empty(), FoundryCli.locate(invalid, null, executable.getParent().toString(), WINDOWS));
        assertEquals(Optional.of(executable), FoundryCli.locate(executable.toString(), null, null, WINDOWS));
    }

    @Test
    void locatesTheExecutableInAQuotedPathDirectory() throws IOException {
        final Path executable = this.executableInPath();
        final String path = "\"" + executable.getParent() + "\"";

        assertEquals(Optional.of(executable), FoundryCli.locate(null, null, path, WINDOWS));
    }

    @Test
    void locatesTheExecutableInAPathDirectoryEndingWithASpace() throws IOException {
        assumeFalse(WINDOWS, "Windows directory names cannot end with a space");
        final Path folder = Files.createDirectory(this.directory.resolve("Foundry installs "));
        final Path executable = Files.copy(JAVA, folder.resolve("bedrock-foundry"), StandardCopyOption.COPY_ATTRIBUTES);
        Files.createDirectory(this.directory.resolve("Foundry installs"));

        assertEquals(Optional.of(executable), FoundryCli.locate(null, null, folder.toString(), false));
    }

    @Test
    void skipsMalformedPathEntriesAndFindsTheNextExecutable() throws IOException {
        final Path executable = this.executableInPath();
        final String path = "invalid\u0000directory" + File.pathSeparator + executable.getParent();

        assertEquals(Optional.of(executable), FoundryCli.locate(null, null, path, WINDOWS));
    }

    @Test
    void listsInstalledAndUninstalledServers() throws Exception {
        assertEquals(LISTED, fake("list").servers());
    }

    @Test
    void reportsFoundrysErrorWhenListingFails() throws Exception {
        final FoundryCli cli = fake("list-failure");

        final IOException error = assertThrows(IOException.class, cli::servers);
        assertEquals(LOCKED, error.getMessage());
    }

    @Test
    void listsPromptlyWhileAHelperFoundryStartedStillHoldsItsOutput() throws Exception {
        final Path helperPid = this.directory.resolve("helper.pid");
        final FoundryCli cli = fake("list-with-helper", helperPid.toString());
        try {
            final Instant start = Instant.now();
            assertEquals(LISTED, cli.servers());
            assertTrue(Duration.between(start, Instant.now()).compareTo(Duration.ofSeconds(10)) < 0,
                    "Listing waited for the helper that inherited Foundry's output");
        } finally {
            if (Files.exists(helperPid)) {
                ProcessHandle.of(Long.parseLong(Files.readString(helperPid).strip())).ifPresent(ProcessHandle::destroyForcibly);
            }
        }
    }

    @Test
    void listsAfterHeavyStderrWhileTheTwoCommonPoolWorkersAreOccupied() throws Exception {
        final Process check = new ProcessBuilder(JAVA.toString(), "-Djava.util.concurrent.ForkJoinPool.common.parallelism=2",
                "-cp", classPath(FoundryCliTest.class, FoundryCli.class, JsonParser.class), ConstrainedList.class.getName())
                .redirectErrorStream(true)
                .start();
        try {
            assertTrue(check.waitFor(15, TimeUnit.SECONDS), "Listing stalled with a constrained common pool");
            assertEquals(0, check.exitValue(), new String(check.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        } finally {
            if (check.isAlive()) {
                check.destroyForcibly();
            }
        }
    }

    @Test
    void joinsTheReportedAddressAndStopsByClosingFoundrysInput() throws Exception {
        final Path closed = this.directory.resolve("input-closed");
        final HostedServer hosted = fake("run", closed.toString()).run(SERVER);
        try {
            await(() -> hosted.state() == HostedServer.State.READY);
            assertEquals("127.0.0.1:19140", hosted.address());
            assertEquals(STARTED_LOG, hosted.lastLog());
        } finally {
            hosted.stop();
        }
        await(() -> hosted.state() == HostedServer.State.STOPPED);
        assertTrue(Files.exists(closed));
    }

    @Test
    void skipsIncompleteEventsAndPublishesStoppedAfterInputCloses() throws Exception {
        final HostedServer hosted = fake("incomplete-run").run(SERVER);
        try {
            await(() -> STARTED_LOG.equals(hosted.lastLog()));
            assertEquals(HostedServer.State.STARTING, hosted.state());
        } finally {
            hosted.stop();
        }
        await(() -> hosted.state() == HostedServer.State.STOPPED);
    }

    @Test
    void reportsWhyAServerStoppedBeforeItWasReady() throws Exception {
        final HostedServer hosted = fake("run-failure").run(SERVER);
        await(() -> hosted.state() == HostedServer.State.FAILED);
        assertEquals(BEFORE_READY_FAILURE, hosted.failure());
    }

    private Path executableInPath() throws IOException {
        final Path folder = Files.createDirectory(this.directory.resolve("Foundry installs"));
        return Files.copy(JAVA, folder.resolve(WINDOWS ? "bedrock-foundry.exe" : "bedrock-foundry"),
                StandardCopyOption.COPY_ATTRIBUTES);
    }

    private static FoundryCli fake(final String scenario, final String... arguments) throws URISyntaxException {
        final List<String> launch = new ArrayList<>(List.of("-cp", classPath(FakeFoundry.class), FakeFoundry.class.getName(), scenario));
        launch.addAll(List.of(arguments));
        return new FoundryCli(JAVA, launch);
    }

    private static String classPath(final Class<?>... types) throws URISyntaxException {
        final List<String> locations = new ArrayList<>();
        for (final Class<?> type : types) {
            locations.add(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        }
        return String.join(File.pathSeparator, locations);
    }

    static void await(final BooleanSupplier condition) throws InterruptedException {
        final Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (!condition.getAsBoolean()) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("Condition was not met within 10 seconds");
            }
            Thread.sleep(20);
        }
    }

    public static class ConstrainedList {

        public static void main(final String[] args) throws Exception {
            final ForkJoinPool pool = ForkJoinPool.commonPool();
            final CountDownLatch occupied = new CountDownLatch(2);
            final CountDownLatch release = new CountDownLatch(1);
            try {
                for (int worker = 0; worker < 2; worker++) {
                    pool.execute(() -> {
                        occupied.countDown();
                        try {
                            release.await();
                        } catch (final InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                }
                if (pool.getParallelism() != 2 || !occupied.await(5, TimeUnit.SECONDS)) {
                    throw new AssertionError("Expected both common-pool workers to be occupied");
                }
                final List<FoundryServer> servers = fake("noisy-list").serversAsync().get(8, TimeUnit.SECONDS);
                if (!LISTED.equals(servers)) {
                    throw new AssertionError("Unexpected server list: " + servers);
                }
            } finally {
                release.countDown();
            }
        }
    }

    public static class FakeFoundry {

        public static void main(final String[] args) throws IOException {
            final List<String> command = List.of(args);
            final String scenario = args[0];
            if ("helper".equals(scenario)) {
                try {
                    Thread.sleep(Duration.ofSeconds(60));
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            final int firstCommandArgument = "run".equals(scenario) || "list-with-helper".equals(scenario) ? 2 : 1;
            final List<String> expected = switch (scenario) {
                case "list", "noisy-list", "list-failure", "list-with-helper" -> List.of("server", "list", "--json");
                default -> List.of("server", "run", ID_TEXT, "--json");
            };
            if (!expected.equals(command.subList(firstCommandArgument, command.size()))) {
                throw new AssertionError("Unexpected Foundry arguments: " + command);
            }
            switch (scenario) {
                case "list", "noisy-list" -> {
                    if ("noisy-list".equals(scenario)) {
                        System.err.print("Foundry startup diagnostic\n".repeat(40_000));
                    }
                    System.out.print(LIST_JSON);
                }
                case "list-with-helper" -> {
                    // The helper inherits Foundry's output and outlives it, like a spawned updater.
                    // Only the test classes are on this process's class path, so avoid FoundryCliTest's static state.
                    final String java = ProcessHandle.current().info().command().orElseThrow();
                    final Process helper = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                            FakeFoundry.class.getName(), "helper")
                            .redirectInput(ProcessBuilder.Redirect.INHERIT)
                            .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                            .redirectError(ProcessBuilder.Redirect.INHERIT)
                            .start();
                    Files.writeString(Path.of(args[1]), Long.toString(helper.pid()));
                    System.out.print(LIST_JSON);
                    System.out.flush();
                }
                case "list-failure" -> {
                    System.err.println(LOCKED);
                    System.exit(1);
                }
                case "run-failure" -> {
                    System.err.println(BEFORE_READY_FAILURE);
                    System.exit(1);
                }
                case "run", "incomplete-run" -> {
                    if ("incomplete-run".equals(scenario)) {
                        System.out.println("""
                                {"event":"ready"}
                                {"event":"ready","host":"127.0.0.1","port":{}}
                                {"event":"log","line":null}
                                {"event":[]}
                                """);
                    }
                    System.out.println("{\"event\":\"log\",\"line\":\"" + STARTED_LOG + "\"}");
                    if ("run".equals(scenario)) {
                        System.out.println("{\"event\":\"ready\",\"host\":\"127.0.0.1\",\"port\":19140}");
                    }
                    System.in.transferTo(OutputStream.nullOutputStream());
                    if ("run".equals(scenario)) {
                        Files.createFile(Path.of(args[1]));
                    }
                    System.out.println("{\"event\":\"stopped\"}");
                }
                default -> throw new AssertionError("Unknown fake Foundry scenario: " + scenario);
            }
        }
    }

}
