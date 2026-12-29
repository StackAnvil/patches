/*
 * This file is part of ViaFabricPlus Bedrock - https://github.com/ViaVersionAddons/viafabricplus-bedrock
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package net.pistonmaster.stackanvil.realms;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class BedrockRealmArchiveTest {
    @TempDir Path directory;

    @Test
    void worldUploadsRejectMissingDatabaseAndEscapingPaths() throws IOException {
        final Path world = this.archive("world.mcworld", "level.dat", "db/000001.ldb");
        assertDoesNotThrow(() -> BedrockRealmTransfer.validateWorld(world));
        assertThrows(
                IOException.class,
                () ->
                        BedrockRealmTransfer.validateWorld(
                                this.archive("missing.mcworld", "level.dat")));
        assertThrows(
                IOException.class,
                () ->
                        BedrockRealmTransfer.validateWorld(
                                this.archive(
                                        "escaping.mcworld",
                                        "level.dat",
                                        "db/000001.ldb",
                                        "../outside")));
    }

    @Test
    void packVersionsCannotBeTruncatedOrOverflow() throws IOException {
        for (final String version :
                new String[] {"[1, 0.5, 0]", "[1, 2147483648, 0]", "[1, -1, 0]", "[1, 0]"}) {
            final Path pack = this.directory.resolve("pack.mcpack");
            try (var output = new ZipOutputStream(Files.newOutputStream(pack))) {
                output.putNextEntry(new ZipEntry("manifest.json"));
                output.write(
                        ("{\"header\":{\"uuid\":\"00000000-0000-0000-0000-000000000001\",\"version\":"
                                        + version
                                        + "},\"modules\":[{\"type\":\"resources\"}]}")
                                .getBytes(StandardCharsets.UTF_8));
            }
            assertThrows(IOException.class, () -> BedrockRealmPack.read(pack));
        }
    }

    private Path archive(final String name, final String... entries) throws IOException {
        final Path path = this.directory.resolve(name);
        try (var output = new ZipOutputStream(Files.newOutputStream(path))) {
            for (final String entry : entries) {
                output.putNextEntry(new ZipEntry(entry));
                output.write(1);
                output.closeEntry();
            }
        }
        return path;
    }
}
