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

package net.pistonmaster.stackanvil.oreui;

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
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipInputStream;
import org.tukaani.xz.XZInputStream;

/** The versioned OreUI stylesheet and font faces remain separate from classic JSON UI assets. */
public final class OreUiAssets {
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    /** A ZIP with stored entries inside one xz stream; its manifest digest covers the xz bytes. */
    private static final String ROOT = "/assets/viafabricplus-bedrock/builtin_oreui.zip.xz";
    /** A 64 MiB LZMA2 dictionary plus decoder state, in KiB. */
    private static final int XZ_MEMORY_LIMIT_KIB = 65 * 1024;
    private static OreUiAssets bundled;
    private final Map<String, byte[]> files;
    private final List<Face> faces;
    private final String stylesheet;
    private final List<String> images;
    private final List<String> themes;
    private final Map<String, Map<String, String>> texts = new ConcurrentHashMap<>();

    private OreUiAssets(final Map<String, byte[]> files, final List<Face> faces, final String stylesheet, final List<String> images,
                        final List<String> themes) {
        this.files = Map.copyOf(files); this.faces = List.copyOf(faces); this.stylesheet = stylesheet; this.images = List.copyOf(images);
        this.themes = List.copyOf(themes);
    }

    public static synchronized OreUiAssets bundled() throws IOException {
        if (bundled == null) {
            final byte[] archive = resource(ROOT, MAX_BYTES);
            final JsonObject manifest;
            try { manifest = json(resource(ROOT + ".manifest.json", 8192)); }
            catch (final RuntimeException failure) { throw new IOException("Invalid OreUI bundle identity", failure); }
            bundled = read(archive, manifest);
        }
        return bundled;
    }

    public static OreUiAssets read(final byte[] archive, final JsonObject manifest) throws IOException {
        try {
            if (archive.length > MAX_BYTES || manifest.get("format").getAsInt() != 1
                    || !manifest.get("version").getAsString().equals("1.26.70.3")
                    || manifest.get("size").getAsInt() != archive.length
                    || !manifest.get("sha256").getAsString().equals(hash(archive))) throw new IOException("OreUI bundle identity mismatch");
            final Map<String, byte[]> files = new LinkedHashMap<>();
            long total = 0;
            try (var xz = new XZInputStream(new ByteArrayInputStream(archive), XZ_MEMORY_LIMIT_KIB); var zip = new ZipInputStream(xz)) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    final String name = entry.getName();
                    if (entry.isDirectory() || files.size() >= 256 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0
                            || name.contains("..") || !name.matches("(?:oreui\\.json|NOTICE\\.txt|hbui/gameplay-[0-9a-f]+\\.css|hbui/(?:menus|gameplay)-theme-[0-9a-f]+\\.css|hbui/fonts/[^/]+\\.(?:otf|ttf)|hbui/assets/animation-[0-9a-f]+\\.gif|hbui/assets/[A-Za-z0-9_.@-]+-[0-9a-f]+\\.png|texts/[a-z]{2}_[A-Z]{2}\\.lang)"))
                        throw new IOException("Invalid OreUI bundle path");
                    final byte[] bytes = zip.readNBytes(16 * 1024 * 1024 + 1);
                    total += bytes.length;
                    if (bytes.length == 0 || bytes.length > 16 * 1024 * 1024 || total > MAX_BYTES || files.putIfAbsent(name, bytes) != null)
                        throw new IOException("Invalid OreUI bundle contents");
                }
                // The ZIP reader stops at the central directory. Read the rest so the xz check runs.
                xz.transferTo(OutputStream.nullOutputStream());
            }
            final var descriptor = json(required(files, "oreui.json"));
            final String stylesheet = descriptor.get("stylesheet").getAsString();
            if (descriptor.get("format").getAsInt() != 1 || !descriptor.get("version").getAsString().equals("1.26.70.3")
                    || !stylesheet.matches("hbui/gameplay-[0-9a-f]+\\.css")) throw new IOException("Invalid OreUI descriptor");
            required(files, stylesheet); required(files, "NOTICE.txt");
            final var definitions = descriptor.getAsJsonArray("fonts");
            if (definitions.isEmpty() || definitions.size() > 32) throw new IOException("Invalid OreUI font registry");
            final List<Face> faces = new ArrayList<>();
            final Set<String> keys = new HashSet<>();
            for (final var entry : definitions) {
                final var definition = entry.getAsJsonObject();
                final var face = new Face(definition.get("family").getAsString(), definition.get("file").getAsString(),
                        definition.get("weight").getAsInt(), definition.get("style").getAsString(), definition.get("sdf").getAsString().equals("off"));
                if (face.family.isEmpty() || face.family.length() > 128 || !face.file.matches("hbui/fonts/[^/]+\\.(?:otf|ttf)")
                        || face.weight != 400 && face.weight != 700 || !Set.of("normal", "italic").contains(face.style)
                        || !Set.of("default", "off").contains(definition.get("sdf").getAsString())
                        || !keys.add(face.family + "\0" + face.weight + "\0" + face.style)) throw new IOException("Invalid OreUI face registration");
                required(files, face.file); faces.add(face);
            }
            final List<String> images = new ArrayList<>();
            if (descriptor.has("images")) for (final var image : descriptor.getAsJsonArray("images")) {
                final String path = image.getAsString();
                if (!path.matches("hbui/assets/(?:animation-[0-9a-f]+\\.gif|[A-Za-z0-9_.@-]+-[0-9a-f]+\\.png)") || images.contains(path))
                    throw new IOException("Invalid OreUI image registration");
                final byte[] bytes = required(files, path);
                final int width, height;
                if (path.endsWith(".png")) {
                    // Theme images are PNG; the IHDR chunk follows the signature.
                    if (bytes.length < 24 || (bytes[0] & 255) != 0x89 || !new String(bytes, 1, 3, StandardCharsets.US_ASCII).equals("PNG")
                            || !new String(bytes, 12, 4, StandardCharsets.US_ASCII).equals("IHDR"))
                        throw new IOException("Invalid OreUI PNG image");
                    width = (bytes[16] & 255) << 24 | (bytes[17] & 255) << 16 | (bytes[18] & 255) << 8 | bytes[19] & 255;
                    height = (bytes[20] & 255) << 24 | (bytes[21] & 255) << 16 | (bytes[22] & 255) << 8 | bytes[23] & 255;
                } else {
                    if (bytes.length < 13 || !(new String(bytes, 0, 6, StandardCharsets.US_ASCII).equals("GIF89a")
                            || new String(bytes, 0, 6, StandardCharsets.US_ASCII).equals("GIF87a")))
                        throw new IOException("Invalid OreUI GIF image");
                    width = (bytes[6] & 255) | (bytes[7] & 255) << 8;
                    height = (bytes[8] & 255) | (bytes[9] & 255) << 8;
                }
                if (width == 0 || height == 0 || width > 2048 || height > 2048) throw new IOException("Invalid OreUI image dimensions");
                images.add(path);
            }
            if (!images.equals(files.keySet().stream().filter(path -> path.startsWith("hbui/assets/")).sorted().toList()))
                throw new IOException("OreUI images do not match the descriptor");
            // Theme stylesheets in page load order: menus, then gameplay.
            final List<String> themes = new ArrayList<>();
            if (descriptor.has("themes")) for (final var theme : descriptor.getAsJsonArray("themes")) {
                final String path = theme.getAsString();
                if (!path.matches("hbui/(?:menus|gameplay)-theme-[0-9a-f]+\\.css") || themes.contains(path))
                    throw new IOException("Invalid OreUI theme registration");
                required(files, path);
                themes.add(path);
            }
            if (!themes.equals(files.keySet().stream().filter(path -> path.matches("hbui/(?:menus|gameplay)-theme-.*")).sorted()
                    .sorted((a, b) -> Boolean.compare(a.contains("/gameplay-theme"), b.contains("/gameplay-theme"))).toList()))
                throw new IOException("OreUI themes do not match the descriptor");
            return new OreUiAssets(files, faces, stylesheet, images, themes);
        } catch (final RuntimeException failure) { throw new IOException("Invalid OreUI bundle", failure); }
    }

    public List<Face> faces() { return this.faces; }

    /** Target gameplay's regular face order. The caller supplies its primary family and native-case locale. */
    public List<Face> regularFaces(final String primaryFamily, final String locale) {
        final List<String> families = new ArrayList<>();
        families.add(primaryFamily);
        if (locale.startsWith("ja"))
            families.addAll(List.of("Noto Sans JP", "Noto Sans TC", "Noto Sans SC", "Noto Sans KR", "Noto Sans"));
        else if (locale.equals("zh_TW"))
            families.addAll(List.of("Noto Sans TC", "Noto Sans SC", "Noto Sans JP", "Noto Sans KR", "Noto Sans"));
        else if (locale.equals("zh_CN"))
            families.addAll(List.of("Noto Sans SC", "Noto Sans TC", "Noto Sans JP", "Noto Sans KR", "Noto Sans"));
        else if (locale.startsWith("ko"))
            families.addAll(List.of("Noto Sans KR", "Noto Sans TC", "Noto Sans SC", "Noto Sans JP", "Noto Sans"));
        else if (locale.startsWith("ar_"))
            families.addAll(List.of("Noto Sans AR", "Noto Sans", "Noto Sans KR", "Noto Sans TC", "Noto Sans SC", "Noto Sans JP"));
        else
            families.addAll(List.of("Noto Sans", "Noto Sans SC", "Noto Sans TC", "Noto Sans JP", "Noto Sans KR", "Noto Sans AR"));
        families.addAll(List.of("Noto Sans Mongolian", "Noto Sans Syriac", "Noto Sans TamilSupplement"));
        // Preserve unavailable slots and aliases for the ordinary assignment and line-construction contracts.
        return families.stream().map(name -> this.faces.stream().filter(face -> face.family.equals(name)
                && face.weight == 400 && face.style.equals("normal")).findFirst().orElse(null)).toList();
    }

    public List<String> images() { return this.images; }
    public byte[] image(final String name) throws IOException {
        if (!this.images.contains(name)) throw new IOException("OreUI image does not belong to this bundle");
        return required(this.files, name).clone();
    }
    public String stylesheet() { return new String(this.files.get(this.stylesheet), StandardCharsets.UTF_8); }
    /** The theme stylesheets in page load order. */
    public List<String> themes() {
        return this.themes.stream().map(path -> new String(this.files.get(path), StandardCharsets.UTF_8)).toList();
    }
    /**
     * The OreUI string for a key in the bundled language that matches a Java language code such as {@code de_de}.
     * Missing languages and keys use {@code en_US}; a key missing there too is returned as-is.
     */
    public String text(final String language, final String key) {
        for (final String candidate : new String[] {language, "en_US"}) {
            final String value = this.texts(candidate).get(key);
            if (value != null) return value;
        }
        return key;
    }

    private Map<String, String> texts(final String language) {
        return this.texts.computeIfAbsent(language.toLowerCase(Locale.ROOT), lower -> {
            final Map<String, String> values = new HashMap<>();
            for (final var file : this.files.entrySet()) {
                if (!file.getKey().startsWith("texts/") || !file.getKey().substring(6).toLowerCase(Locale.ROOT).equals(lower + ".lang"))
                    continue;
                for (final String line : new String(file.getValue(), StandardCharsets.UTF_8).split("\r?\n")) {
                    final int equals = line.indexOf('=');
                    if (line.startsWith("#") || equals <= 0) continue;
                    // A tab starts a trailing comment in Bedrock language files.
                    final int comment = line.indexOf('\t', equals);
                    values.putIfAbsent(line.substring(0, equals).trim(), line.substring(equals + 1, comment < 0 ? line.length() : comment));
                }
            }
            return Map.copyOf(values);
        });
    }

    byte[] font(final Face face) throws IOException {
        if (!this.faces.contains(face)) throw new IOException("OreUI face does not belong to this bundle");
        return required(this.files, face.file);
    }

    private static byte[] required(final Map<String, byte[]> files, final String name) throws IOException {
        final byte[] bytes = files.get(name);
        if (bytes == null) throw new IOException("Missing OreUI bundle file: " + name);
        return bytes;
    }
    private static JsonObject json(final byte[] bytes) { return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject(); }
    private static String hash(final byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (final NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static byte[] resource(final String name, final int limit) throws IOException {
        try (InputStream input = OreUiAssets.class.getResourceAsStream(name)) {
            if (input == null) throw new IOException("Missing bundled OreUI assets");
            final byte[] bytes = input.readNBytes(limit + 1);
            if (bytes.length == 0 || bytes.length > limit) throw new IOException("Invalid bundled OreUI asset size");
            return bytes;
        }
    }
    public record Face(String family, String file, int weight, String style, boolean sdfOff) { }
}
