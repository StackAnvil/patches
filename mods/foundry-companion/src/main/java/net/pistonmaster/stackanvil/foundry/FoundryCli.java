package net.pistonmaster.stackanvil.foundry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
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
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Runs the Bedrock Foundry command line, which owns add-on downloads, server files, and BDS processes. */
public final class FoundryCli {

    private static final long LIST_TIMEOUT_SECONDS = 30;
    // Listing blocks on the child process, so it runs off the client thread and the common pool.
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
                final Path file = pathEntry(directory).resolve(name);
                if (isExecutableFile(file)) {
                    return Optional.of(file);
                }
            } catch (final InvalidPathException ignored) {
                // One malformed PATH entry must not prevent searching the rest.
            }
        }
        return Optional.empty();
    }

    /**
     * A PATH entry is literal, so a directory name may begin or end with a space. Windows also
     * accepts an entry wrapped in double quotes.
     */
    static Path pathEntry(final String entry) {
        if (entry.length() >= 2 && entry.startsWith("\"") && entry.endsWith("\"")) {
            return Path.of(entry.substring(1, entry.length() - 1));
        }
        return Path.of(entry);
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

    /**
     * Lists the servers. Foundry writes to temporary files instead of pipes: a helper process that
     * inherits Foundry's output can keep a pipe open after Foundry exits, and a blocked pipe read
     * cannot be interrupted on every platform. Reading a file never waits for its other writers.
     */
    public List<FoundryServer> servers() throws IOException {
        final Path output = Files.createTempFile("stackanvil-foundry-list-", ".json");
        Path errors = null;
        Process process = null;
        try {
            errors = Files.createTempFile("stackanvil-foundry-list-", ".log");
            process = this.command("server", "list", "--json")
                    .redirectInput(ProcessBuilder.Redirect.PIPE)
                    .redirectOutput(output.toFile())
                    .redirectError(errors.toFile())
                    .start();
            process.getOutputStream().close();
            if (!process.waitFor(LIST_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("Bedrock Foundry did not list its servers within " + LIST_TIMEOUT_SECONDS + " seconds.");
            }
            if (process.exitValue() != 0) {
                throw new IOException(firstLine(Files.readString(errors, StandardCharsets.UTF_8), "Bedrock Foundry could not list its servers."));
            }
            return parseServers(Files.readString(output, StandardCharsets.UTF_8));
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Listing Bedrock Foundry servers was interrupted.", e);
        } finally {
            if (process != null && process.isAlive()) {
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
            deleteTemporary(output);
            if (errors != null) {
                deleteTemporary(errors);
            }
        }
    }

    /** Windows cannot delete a file that a surviving helper still holds open; retry at exit. */
    private static void deleteTemporary(final Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (final IOException e) {
            file.toFile().deleteOnExit();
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

}
