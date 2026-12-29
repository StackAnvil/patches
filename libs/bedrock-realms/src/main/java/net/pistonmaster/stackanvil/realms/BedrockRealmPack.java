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

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipFile;

/** Reads the manifest of an exported native pack without extracting its files. */
public record BedrockRealmPack(
        String id, String name, JsonArray version, String kind, List<String> subpacks) {
    public static BedrockRealmPack read(final Path path) throws IOException {
        try (ZipFile archive = new ZipFile(path.toFile())) {
            final var manifestEntry = archive.getEntry("manifest.json");
            if (manifestEntry == null)
                throw new IOException("Choose a .mcpack archive containing manifest.json");
            final byte[] bytes;
            try (var input = archive.getInputStream(manifestEntry)) {
                bytes = input.readNBytes(1048577);
            }
            if (bytes.length > 1048576) throw new IOException("Pack manifest is too large");
            final JsonObject manifest =
                    JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            final JsonObject header = object(manifest, "header");
            final String id = UUID.fromString(text(header, "uuid")).toString();
            final JsonArray version = array(header, "version");
            if (version.size() != 3
                    || version.asList().stream()
                            .anyMatch(
                                    value ->
                                            !value.isJsonPrimitive()
                                                    || !value.getAsJsonPrimitive().isNumber()
                                                    || !validVersion(value)))
                throw new IOException("Pack version must contain three non-negative numbers");
            String kind = "";
            for (final JsonElement value : array(manifest, "modules")) {
                if (!value.isJsonObject()) continue;
                final String type = text(value.getAsJsonObject(), "type");
                if (type.equals("resources")) kind = "resourcePacks";
                else if (type.equals("data") || type.equals("script")) kind = "behaviorPacks";
            }
            if (kind.isBlank())
                throw new IOException("This archive is not a resource or behavior pack");
            final List<String> subpacks =
                    array(manifest, "subpacks").asList().stream()
                            .filter(JsonElement::isJsonObject)
                            .map(JsonElement::getAsJsonObject)
                            .map(pack -> text(pack, "name"))
                            .toList();
            return new BedrockRealmPack(
                    id, text(header, "name"), version.deepCopy(), kind, subpacks);
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw new IOException("Invalid Bedrock pack manifest", error);
        }
    }

    private static boolean validVersion(final JsonElement value) {
        try {
            return value.getAsBigDecimal().intValueExact() >= 0;
        } catch (ArithmeticException | NumberFormatException error) {
            return false;
        }
    }

    public JsonObject settings(final int position) {
        final JsonObject settings = new JsonObject();
        settings.addProperty("packId", this.id);
        settings.add("version", this.version.deepCopy());
        settings.addProperty("position", position);
        settings.addProperty("subpackIndex", -1);
        settings.addProperty("isMarketplacePack", false);
        return settings;
    }
}
