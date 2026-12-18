package net.pistonmaster.stackanvil.foundry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;

/** Extract only the host binary from this mod, on the listing worker. */
final class BundledFoundry {
    private static Path executable;

    private BundledFoundry() {
    }

    static String resource(final String system, final String architecture) throws IOException {
        final String os = system.toLowerCase(Locale.ROOT);
        if ("amd64".equalsIgnoreCase(architecture) || "x86_64".equalsIgnoreCase(architecture)) {
            if (os.startsWith("windows")) return "windows/bedrock-foundry.exe";
            if (os.equals("linux")) return "linux/bedrock-foundry";
        }
        throw new IOException("Bedrock Foundry requires Windows or Linux on x86-64.");
    }

    static synchronized Path executable() throws IOException {
        if (executable == null) {
            final String name = resource(System.getProperty("os.name"), System.getProperty("os.arch"));
            final FabricLoader loader = FabricLoader.getInstance();
            final Path source = loader.getModContainer("stackanvil_foundry").orElseThrow()
                    .findPath("stackanvil-foundry/" + name)
                    .orElseThrow(() -> new IOException("Missing bundled Bedrock Foundry. Reinstall the companion mod."));
            executable = install(source, loader.getGameDir().resolve(".fabric/stackanvil-foundry"));
        }
        return executable;
    }

    static Path install(final Path source, final Path directory) throws IOException {
        Files.createDirectories(directory);
        final Path target = directory.resolve(source.getFileName().toString());
        if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) && Files.isExecutable(target)
                && Files.mismatch(source, target) == -1) return target;

        final Path temporary = Files.createTempFile(directory, "foundry-", ".tmp");
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            if (!target.toString().endsWith(".exe")) {
                Files.setPosixFilePermissions(temporary, PosixFilePermissions.fromString("rwx------"));
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        if (!Files.isExecutable(target)) throw new IOException("The launcher cannot execute bundled Bedrock Foundry.");
        return target;
    }
}
