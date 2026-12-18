package net.pistonmaster.stackanvil.foundry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BundledFoundryTest {
    @TempDir
    Path root;

    @Test
    void selectsPackagedBinariesAndRejectsUnsupportedPlatforms() throws Exception {
        for (final String system : new String[]{"Windows 11", "Linux"}) {
            final String name = BundledFoundry.resource(system, "amd64");
            try (var stream = getClass().getResourceAsStream("/stackanvil-foundry/" + name)) {
                assertEquals(system.startsWith("Windows") ? 'M' : 0x7f, stream.read());
            }
        }
        assertThrows(IOException.class, () -> BundledFoundry.resource("Mac OS X", "x86_64"));
        assertThrows(IOException.class, () -> BundledFoundry.resource("Linux", "aarch64"));
    }

    @Test
    void replacesStaleExecutableAndReusesAnUnchangedCopy() throws Exception {
        final String name = System.getProperty("os.name").startsWith("Windows") ? "foundry.exe" : "foundry";
        final Path source = Files.writeString(root.resolve(name), "current");
        final Path cache = Files.createDirectory(root.resolve("game instance"));
        final Path stale = Files.writeString(cache.resolve(name), "old");
        final Path installed = BundledFoundry.install(source, cache);
        assertEquals(stale, installed);
        assertEquals("current", Files.readString(installed));
        assertTrue(Files.isExecutable(installed));
        final Path link = Files.createLink(root.resolve("original"), installed);
        assertTrue(Files.isSameFile(link, BundledFoundry.install(source, cache)));
    }
}
