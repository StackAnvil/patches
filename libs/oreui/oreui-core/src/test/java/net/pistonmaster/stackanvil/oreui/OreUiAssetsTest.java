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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class OreUiAssetsTest {
    private static final String IMAGE = "hbui/assets/animation-ab.gif";
    private static Map<String, byte[]> files() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("oreui.json", ("{\"format\":1,\"version\":\"1.26.70.3\",\"stylesheet\":\"hbui/gameplay-ab.css\","
                + "\"fonts\":[{\"family\":\"Fixture\",\"file\":\"hbui/fonts/minimal.ttf\",\"weight\":400,\"style\":\"normal\",\"sdf\":\"default\"}],"
                + "\"images\":[\"" + IMAGE + "\"]}").getBytes(StandardCharsets.UTF_8));
        files.put("NOTICE.txt", new byte[]{1}); files.put("hbui/gameplay-ab.css", new byte[]{1});
        files.put("hbui/fonts/minimal.ttf", new byte[]{1}); files.put(IMAGE, OreUiAnimationTest.animation());
        return files;
    }
    private static OreUiAssets read(final Map<String, byte[]> files) throws Exception {
        final var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(new XZOutputStream(output, new LZMA2Options()))) {
            for (final var file : files.entrySet()) { zip.putNextEntry(new ZipEntry(file.getKey())); zip.write(file.getValue()); zip.closeEntry(); }
        }
        final byte[] bytes = output.toByteArray();
        final var manifest = new JsonObject(); manifest.addProperty("format", 1); manifest.addProperty("version", "1.26.70.3");
        manifest.addProperty("size", bytes.length); manifest.addProperty("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        return OreUiAssets.read(bytes, manifest);
    }
    @Test void exposesOnlyRegisteredImagesWithoutAllowingCallersToMutateTheBundle() throws Exception {
        final var files = files(); final var assets = read(files);
        final byte[] copy = assets.image(IMAGE); copy[0] = 0;
        assertArrayEquals(files.get(IMAGE), assets.image(IMAGE));
        assertThrows(IOException.class, () -> assets.image("hbui/fonts/minimal.ttf"));
        assertThrows(UnsupportedOperationException.class, () -> assets.images().clear());
    }
    @Test void resolvesTextsInTheMatchingLanguageAndFallsBackToAmericanEnglish() throws Exception {
        final var files = files();
        files.put("texts/en_US.lang", "hbui.gameplay.DeathScreen.youDied=You Died!\r\nhbui.gameplay.DeathScreen.respawn=Respawn\t#comment\r\n"
                .getBytes(StandardCharsets.UTF_8));
        files.put("texts/de_DE.lang", "hbui.gameplay.DeathScreen.youDied=Gestorben!\n".getBytes(StandardCharsets.UTF_8));
        final var assets = read(files);
        assertEquals("Gestorben!", assets.text("de_de", "hbui.gameplay.DeathScreen.youDied"));
        assertEquals("Respawn", assets.text("de_de", "hbui.gameplay.DeathScreen.respawn"));
        assertEquals("You Died!", assets.text("xx_xx", "hbui.gameplay.DeathScreen.youDied"));
        assertEquals("missing.key", assets.text("en_us", "missing.key"));
    }
    @Test void refusesUnregisteredMissingAndMalformedImagesDespiteAValidOuterChecksum() throws Exception {
        final var files = files(); final byte[] image = files.remove(IMAGE);
        assertThrows(IOException.class, () -> read(files));
        files.put(IMAGE, image);
        final var descriptor = JsonParser.parseString(new String(files.get("oreui.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        descriptor.remove("images"); files.put("oreui.json", descriptor.toString().getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> read(files));
        files.put("oreui.json", files().get("oreui.json")); files.put(IMAGE, new byte[]{1, 2, 3});
        assertThrows(IOException.class, () -> read(files));
    }
}
