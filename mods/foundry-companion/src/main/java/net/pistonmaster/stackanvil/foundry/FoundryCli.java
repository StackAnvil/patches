package net.pistonmaster.stackanvil.foundry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Runs the Bedrock Foundry command line, which owns add-on downloads, server files, and BDS processes. */
public final class FoundryCli {

    private static final long LIST_TIMEOUT_SECONDS = 30;
    // Listing waits for the child while both pipes need threads of their own to keep draining.
    private static final Executor LIST_EXECUTOR =
            Executors.newCachedThreadPool(Thread.ofPlatform().daemon().name("Foundry list ", 0).factory());

    private final Path executable;
    private final List<String> launchArguments;

    public FoundryCli(final Path executable) {
        this(executable, List.of());
    }

    FoundryCli(final Path executable, final List<String> launchArguments) {
        this.executable = executable;
        this.launchArguments = List.copyOf(launchArguments);
    }

    public Path executable() {
        return this.executable;
    }

    /**
     * Finds the executable: the configured path first, then {@code BEDROCK_FOUNDRY}, then each {@code PATH} entry.
     * An invalid explicit override leaves the executable unset so it can be corrected.
     */
    public static Optional<Path> locate(final String configured, final String environment, final String path, final boolean windows) {
        for (final String candidate : new String[]{configured, environment}) {
            if (candidate != null && !candidate.isBlank()) {
                try {
                    final Path file = parseExecutablePath(candidate);
                    return isExecutableFile(file) ? Optional.of(file) : Optional.empty();
                } catch (final InvalidPathException e) {
                    return Optional.empty();
                }
            }
        }
        if (path == null) {
            return Optional.empty();
        }
        final String name = windows ? "bedrock-foundry.exe" : "bedrock-foundry";
        for (final String directory : path.split(File.pathSeparator)) {
            if (directory.isBlank()) {
                continue;
            }
            try {
                final Path file = parseExecutablePath(directory).resolve(name);
                if (isExecutableFile(file)) {
                    return Optional.of(file);
                }
            } catch (final InvalidPathException ignored) {
                // One malformed PATH entry must not prevent searching the rest.
            }
        }
        return Optional.empty();
    }

    static Path parseExecutablePath(final String value) {
        String path = value.strip();
        if (path.startsWith("\"") || path.endsWith("\"")) {
            if (path.length() < 2 || !path.startsWith("\"") || !path.endsWith("\"")) {
                throw new InvalidPathException(path, "Unmatched double quote");
            }
            path = path.substring(1, path.length() - 1);
        }
        if (path.isBlank()) {
            throw new InvalidPathException(path, "Empty executable path");
        }
        return Path.of(path);
    }

    static boolean isExecutableFile(final Path path) {
        return Files.isRegularFile(path) && Files.isExecutable(path);
    }

    CompletableFuture<List<FoundryServer>> serversAsync() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return this.servers();
            } catch (final IOException e) {
                throw new CompletionException(e);
            }
        }, LIST_EXECUTOR);
    }

    public List<FoundryServer> servers() throws IOException {
        final Process process = this.command("server", "list", "--json").start();
        try {
            process.getOutputStream().close();
            final CompletableFuture<String> output = read(process.getInputStream());
            final CompletableFuture<String> errors = read(process.getErrorStream());
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIST_TIMEOUT_SECONDS);
            if (!process.waitFor(LIST_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw listTimeout();
            }
            if (process.exitValue() != 0) {
                throw new IOException(firstLine(await(errors, deadline), "Bedrock Foundry could not list its servers."));
            }
            return parseServers(await(output, deadline));
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Listing Bedrock Foundry servers was interrupted.", e);
        } finally {
            // A stalled reader holds its pipe and a list thread. Closing both pipes ends the read;
            // on success the readers have already finished.
            closeQuietly(process.getInputStream());
            closeQuietly(process.getErrorStream());
            if (process.isAlive()) {
                process.destroy();
                try {
                    if (!process.waitFor(1, TimeUnit.SECONDS)) {
                        process.destroyForcibly();
                    }
                } catch (final InterruptedException e) {
                    process.destroyForcibly();
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    /** Starts the server. Closing the returned server's input stops it, also when this game exits. */
    public HostedServer run(final FoundryServer server) throws IOException {
        final Process process = this.command("server", "run", server.id().toString(), "--json").start();
        return new HostedServer(server, process);
    }

    /** Opens the desktop app, where players sign in, download add-ons, and install BDS. */
    public void openDesktop() throws IOException {
        this.command()
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private ProcessBuilder command(final String... arguments) {
        final List<String> command = new ArrayList<>();
        command.add(this.executable.toAbsolutePath().toString());
        command.addAll(this.launchArguments);
        command.addAll(List.of(arguments));
        return new ProcessBuilder(command);
    }

    static List<FoundryServer> parseServers(final String json) {
        final JsonArray array = JsonParser.parseString(json).getAsJsonArray();
        final List<FoundryServer> servers = new ArrayList<>(array.size());
        for (final JsonElement element : array) {
            final JsonObject server = element.getAsJsonObject();
            final List<String> addons = new ArrayList<>();
            for (final JsonElement addon : server.getAsJsonArray("addons")) {
                addons.add(addon.getAsJsonObject().get("name").getAsString());
            }
            final JsonElement version = server.get("version");
            servers.add(new FoundryServer(
                    UUID.fromString(server.get("id").getAsString()),
                    server.get("name").getAsString(),
                    server.get("port").getAsInt(),
                    version == null || version.isJsonNull() ? null : version.getAsString(),
                    List.copyOf(addons)
            ));
        }
        return List.copyOf(servers);
    }

    static String firstLine(final String text, final String fallback) {
        return text.lines().map(String::strip).filter(line -> !line.isEmpty()).findFirst().orElse(fallback);
    }

    private static void closeQuietly(final InputStream stream) {
        try {
            stream.close();
        } catch (final IOException ignored) {
            // The reader reports what it already read.
        }
    }

    private static IOException listTimeout() {
        return new IOException("Bedrock Foundry did not list its servers within " + LIST_TIMEOUT_SECONDS + " seconds.");
    }

    /** A helper process that inherited Foundry's pipes can keep them open after Foundry exits. */
    private static String await(final CompletableFuture<String> stream, final long deadline) throws IOException, InterruptedException {
        try {
            return stream.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (final TimeoutException e) {
            throw listTimeout();
        } catch (final ExecutionException e) {
            return "";
        }
    }

    private static CompletableFuture<String> read(final InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (final IOException e) {
                return "";
            }
        }, LIST_EXECUTOR);
    }

}
