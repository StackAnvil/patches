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

package net.pistonmaster.stackanvil.assets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZOutputStream;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockAssetsTest {
    @Test
    void validatesArchiveBytesAndPreservesResourceContent() throws Exception {
        final byte[] bytes = zip("library/vanilla/pixels", new byte[] {1, 2, 3});
        final var manifest = manifest(bytes, 3);
        final var files = BedrockAssets.readFiles(manifest, "1.26.51", name -> new ByteArrayInputStream(bytes), _ -> null);
        assertEquals(1, files.size());
        assertArrayEquals(new byte[] {1, 2, 3}, files.values().iterator().next());
        bytes[bytes.length - 1] ^= 1;
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest, "1.26.51",
                name -> new ByteArrayInputStream(bytes), _ -> null));
    }

    @Test
    void rejectsATruncatedXzStreamEvenWhenItsChecksumMatches() throws Exception {
        final byte[] valid = zip("library/vanilla/pixels", new byte[] {1, 2, 3});
        // Without its footer the ZIP entry is still readable, so only the xz check can reject it.
        final byte[] truncated = Arrays.copyOf(valid, valid.length - 12);
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest(truncated, 3), "1.26.51",
                name -> new ByteArrayInputStream(truncated), _ -> null));
    }

    @Test
    void rejectsWrongVersionsBeforeReadingArchives() throws Exception {
        final var manifest = manifest(zip("pixels", new byte[] {1}), 1);
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest, "1.26.60", name -> {
            throw new AssertionError("A mismatched bundle must not be loaded");
        }, _ -> null));
    }

    @Test
    void rejectsMissingArchivesAndIncorrectExpandedSizes() throws Exception {
        final byte[] bytes = zip("pixels", new byte[] {1, 2, 3});
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest(bytes, 3), "1.26.51", name -> null, _ -> null));
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest(bytes, 2), "1.26.51",
                name -> new ByteArrayInputStream(bytes), _ -> null));
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest(bytes, 4), "1.26.51",
                name -> new ByteArrayInputStream(bytes), _ -> null));
    }

    @Test
    void rejectsDuplicateResourcesAcrossArchives() throws Exception {
        final byte[] bytes = zip("pixels", new byte[] {1});
        final var manifest = manifest(bytes, 1);
        final var archives = manifest.getAsJsonArray("archives");
        final var second = archives.get(0).getAsJsonObject().deepCopy();
        second.addProperty("name", "builtin-02.zip.xz");
        archives.add(second);
        manifest.addProperty("files", 2);
        manifest.addProperty("expandedBytes", 2);
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest, "1.26.51",
                name -> new ByteArrayInputStream(bytes), _ -> null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../pixels", "/pixels", "textures/../pixels", "textures\\pixels"})
    void rejectsUnsafeResourcePaths(final String path) throws Exception {
        final byte[] bytes = zip(path, new byte[] {1});
        assertThrows(IOException.class, () -> BedrockAssets.readFiles(manifest(bytes, 1), "1.26.51",
                name -> new ByteArrayInputStream(bytes), _ -> null));
    }

    private static JsonObject manifest(final byte[] bytes, final int size) {
        final var manifest = new JsonObject();
        manifest.addProperty("format", 1);
        manifest.addProperty("version", "1.26.51.1");
        manifest.addProperty("protocolVersion", "1.26.51");
        manifest.addProperty("files", 1);
        manifest.addProperty("expandedBytes", size);
        final var archive = new JsonObject();
        archive.addProperty("name", "builtin-01.zip.xz");
        archive.addProperty("sha256", BedrockAssets.hash(bytes));
        archive.addProperty("files", 1);
        archive.addProperty("expandedBytes", size);
        final var archives = new JsonArray();
        archives.add(archive);
        manifest.add("archives", archives);
        return manifest;
    }

    /** A ZIP inside one xz stream, like the bundled archives. */
    private static byte[] zip(final String name, final byte[] contents) throws IOException {
        final var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(new XZOutputStream(output, new LZMA2Options()))) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(contents);
            zip.closeEntry();
        }
        return output.toByteArray();
    }
}
