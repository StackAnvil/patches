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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.tukaani.xz.XZInputStream;

/** Reads and verifies the bounded ZIP/XZ libraries produced by the Bedrock asset bundler. */
public final class BedrockAssets {
    private BedrockAssets() {}

    public static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    public static final int MAX_TOTAL_BYTES = 256 * 1024 * 1024;
    private static final int MAX_ARCHIVE_BYTES = 64 * 1024 * 1024;
    /** The largest LZMA2 dictionary, 64 MiB for the core image bundle, plus decoder state, in KiB. */
    private static final int XZ_MEMORY_LIMIT_KIB = 65 * 1024;
    /**
     * Library archives hold at most 24 MiB and use a 32 MiB dictionary, so six decoders hold about
     * 200 MiB at once. More threads gained little in measurements.
     */
    private static final int DECODER_THREADS = 6;
    private static final int MAX_LOGICAL_FILES = 32768;
    /** ViaBedrock's image bundle, which a shared library reads instead of repeating its textures. */
    public static final String CORE_IMAGES = "/assets/viabedrock/builtin_images.zip.xz";
    /**
     * Reads the library. {@code uiFiles} returns a file of ViaBedrock's bundled UI layer by path, or
     * {@code null}; the core image bundle takes the images it shares with that layer from it.
     */
    public static Map<String, byte[]> readFiles(final JsonObject manifest, final String protocolVersion,
            final ResourceOpener resources, final Function<String, byte[]> uiFiles) throws IOException {
        try {
            final String version = manifest.get("version").getAsString();
            if (manifest.get("format").getAsInt() != 1
                    || !protocolVersion.equals(manifest.get("protocolVersion").getAsString())
                    || !version.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+")
                    || !version.startsWith(protocolVersion + ".")) {
                throw new IOException("Bundled Bedrock assets do not match the target version");
            }
            final int expectedFiles = manifest.get("files").getAsInt();
            final long expectedBytes = manifest.get("expandedBytes").getAsLong();
            final var archives = manifest.getAsJsonArray("archives");
            if (expectedFiles < 1 || expectedFiles > MAX_LOGICAL_FILES
                    || expectedBytes < 0 || expectedBytes > MAX_TOTAL_BYTES
                    || archives.isEmpty() || archives.size() > 16) {
                throw new IOException("Invalid bundled Bedrock asset limits");
            }
            final List<Archive> pending = new ArrayList<>();
            final Set<String> names = new HashSet<>();
            for (final var element : archives) {
                final JsonObject archive = element.getAsJsonObject();
                final String name = archive.get("name").getAsString();
                if (!name.matches("builtin-[0-9]{2}\\.zip\\.xz") || !names.add(name)) {
                    throw new IOException("Invalid bundled Bedrock archive name");
                }
                pending.add(new Archive(name, "Bedrock archive " + name, archive, false));
            }
            // A shared library leaves its textures in the core image bundle. That bundle is derived
            // from the same archives, so its paths complete the manifest totals.
            if (manifest.has("images")) {
                pending.add(new Archive(CORE_IMAGES, "core Bedrock image bundle", manifest.getAsJsonObject("images"), true));
            }
            long declaredFiles = 0;
            long declaredBytes = 0;
            for (final Archive archive : pending) {
                final int files = archive.record().get("files").getAsInt();
                final long bytes = archive.record().get("expandedBytes").getAsLong();
                if (files < 0 || bytes < 0) throw new IOException("Invalid bundled Bedrock archive limits");
                declaredFiles += files;
                declaredBytes += bytes;
            }
            if (declaredFiles != expectedFiles || declaredBytes != expectedBytes) {
                throw new IOException("Bundled Bedrock archive records do not match the manifest totals");
            }
            final Map<String, byte[]> files = new LinkedHashMap<>();
            long total = 0;
            for (final Map<String, byte[]> entries : decode(pending, resources, uiFiles)) {
                for (final var entry : entries.entrySet()) {
                    if (files.putIfAbsent(entry.getKey(), entry.getValue()) != null) {
                        throw new IOException("Duplicate bundled Bedrock resource");
                    }
                    total += entry.getValue().length;
                }
            }
            if (files.size() != expectedFiles || total != expectedBytes) {
                throw new IOException("Incomplete bundled Bedrock resource library");
            }
            return Map.copyOf(files);
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid bundled Bedrock manifest", invalid);
        }
    }

    /** One archive resource and the manifest record that describes it. */
    private record Archive(String name, String description, JsonObject record, boolean skipManifest) {}

    /** Reads and decodes the archives on a small pool and returns their entries in manifest order. */
    private static List<Map<String, byte[]>> decode(final List<Archive> archives, final ResourceOpener resources,
            final Function<String, byte[]> uiFiles) throws IOException {
        if (archives.size() == 1) return List.of(readArchive(archives.getFirst(), resources, uiFiles));
        final int threads = Math.min(archives.size(), DECODER_THREADS);
        try (var executor = Executors.newFixedThreadPool(threads,
                Thread.ofPlatform().name("Bedrock built-in assets ", 0).daemon().factory())) {
            // Decode time follows the expanded size, so the largest archives start first and the pool
            // finishes together. The results keep manifest order.
            final List<Future<Map<String, byte[]>>> futures = new ArrayList<>(Collections.nCopies(archives.size(), null));
            final Comparator<Integer> bySize = Comparator.comparingLong(
                    index -> archives.get(index).record().get("expandedBytes").getAsLong());
            for (final int index : IntStream.range(0, archives.size()).boxed().sorted(bySize.reversed()).toList()) {
                final Archive archive = archives.get(index);
                futures.set(index, executor.submit(() -> readArchive(archive, resources, uiFiles)));
            }
            final List<Map<String, byte[]>> results = new ArrayList<>();
            try {
                for (final var future : futures) results.add(future.get());
            } catch (ExecutionException failed) {
                futures.forEach(future -> future.cancel(true));
                if (failed.getCause() instanceof IOException invalid) throw invalid;
                if (failed.getCause() instanceof RuntimeException invalid) throw invalid;
                throw new IOException("Could not read the bundled Bedrock resources", failed.getCause());
            } catch (InterruptedException interrupted) {
                futures.forEach(future -> future.cancel(true));
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while reading the bundled Bedrock resources", interrupted);
            }
            return results;
        }
    }

    /**
     * Reads one archive, a ZIP with stored entries inside one xz stream. The digest in its manifest
     * record covers the xz bytes, so a changed archive fails before it is decoded.
     */
    private static Map<String, byte[]> readArchive(final Archive archive, final ResourceOpener resources,
            final Function<String, byte[]> uiFiles) throws IOException {
        final byte[] bytes;
        try (InputStream input = resources.open(archive.name())) {
            if (input == null) throw new IOException("Missing " + archive.description());
            bytes = input.readNBytes(MAX_ARCHIVE_BYTES + 1);
        }
        if (bytes.length > MAX_ARCHIVE_BYTES || !hash(bytes).equals(archive.record().get("sha256").getAsString())) {
            throw new IOException("Checksum mismatch in the " + archive.description());
        }
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final int recordFiles = archive.record().get("files").getAsInt();
        final long recordBytes = archive.record().get("expandedBytes").getAsLong();
        long total = 0;
        byte[] imageManifest = null;
        try (var xz = new XZInputStream(new ByteArrayInputStream(bytes), XZ_MEMORY_LIMIT_KIB);
                var zip = new ZipInputStream(xz)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                // The core image bundle describes itself in its own manifest, which is not a library file.
                if (archive.skipManifest() && entry.getName().equals("manifest.json")) {
                    imageManifest = zip.readNBytes(8 * 1024 * 1024 + 1);
                    continue;
                }
                validPath(entry.getName());
                if (entry.isDirectory() || files.size() >= recordFiles) {
                    throw new IOException("Invalid bundled Bedrock archive entry");
                }
                final byte[] content = zip.readNBytes(MAX_FILE_BYTES + 1);
                if (content.length > MAX_FILE_BYTES || (total += content.length) > recordBytes
                        || files.putIfAbsent(entry.getName(), content) != null) {
                    throw new IOException("Invalid bundled Bedrock asset size or duplicate entry");
                }
            }
            // The ZIP reader stops at the central directory. Read the rest so the xz check runs.
            xz.transferTo(OutputStream.nullOutputStream());
        }
        if (imageManifest != null) {
            total += addSharedUiImages(json(imageManifest), files, recordFiles, uiFiles);
        }
        if (files.size() != recordFiles || total != recordBytes) {
            throw new IOException("Incomplete bundled Bedrock archive");
        }
        return files;
    }

    /**
     * Adds the core images that the bundle leaves to ViaBedrock's UI layer. Their records are marked
     * {@code ui}, and the same bytes sit at the path inside the pack, so the core JAR stores them once.
     * The record digest guards that separate file. Returns the added bytes.
     */
    private static long addSharedUiImages(final JsonObject manifest, final Map<String, byte[]> files,
            final int recordFiles, final Function<String, byte[]> uiFiles) throws IOException {
        long total = 0;
        try {
            for (final var element : manifest.getAsJsonArray("files")) {
                final JsonObject record = element.getAsJsonObject();
                if (!record.has("ui") || !record.get("ui").getAsBoolean()) continue;
                final String path = record.get("path").getAsString();
                validPath(path);
                final int separator = path.indexOf('/', "library/".length());
                final byte[] content = path.startsWith("library/") && separator > 0
                        ? uiFiles.apply(path.substring(separator + 1)) : null;
                if (content == null || content.length > MAX_FILE_BYTES || files.size() >= recordFiles
                        || !hash(content).equals(record.get("sha256").getAsString())
                        || files.putIfAbsent(path, content) != null) {
                    throw new IOException("Core image bundle does not match the bundled UI layer: " + path);
                }
                total += content.length;
            }
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid core image bundle manifest", invalid);
        }
        return total;
    }

    /** Opens a library file by name, or a core resource by its absolute path. */
    @FunctionalInterface
    public interface ResourceOpener {
        InputStream open(String name) throws IOException;
    }

    public static String hash(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static JsonObject json(final byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > 8 * 1024 * 1024)
            throw new IOException("Missing or oversized built-in metadata");
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid built-in metadata", invalid);
        }
    }

    public static void validPath(final String name) throws IOException {
        if (name.isEmpty()
                || name.startsWith("/")
                || name.contains("\\")
                || name.contains(":")
                || name.contains("\0")
                || Arrays.stream(name.split("/", -1))
                        .anyMatch(part -> part.isEmpty() || part.equals(".") || part.equals("..")))
            throw new IOException("Invalid persona asset path");
    }

}
