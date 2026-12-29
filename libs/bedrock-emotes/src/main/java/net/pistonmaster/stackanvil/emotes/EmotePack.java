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

package net.pistonmaster.stackanvil.emotes;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Map;

/** Loads native emote previews using the selected account's catalog and receipt. */
public record EmotePack(UUID id, JsonObject animation, BedrockEmoteMessages messages) {
    public static String catalogProduct(final JsonObject response, final UUID pack) throws IOException {
        try {
            final var items = response.getAsJsonObject("data").getAsJsonArray("Items");
            if (items.size() > 2)
                throw new IOException("The emote search exceeded its result limit");
            String product = null;
            for (final var entry : items) {
                final var item = entry.getAsJsonObject();
                final String candidate = item.get("Id").getAsString();
                validateCatalog(item, candidate, pack.toString());
                if (product != null && !product.equals(candidate))
                    throw new IOException("The emote search returned ambiguous products");
                product = candidate;
            }
            if (product == null)
                throw new IOException("This emote is not available in the catalog");
            return product;
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid Bedrock emote search response", invalid);
        }
    }

    public static void validateCatalog(final JsonObject item, final String product, final String pack)
            throws IOException {
        try {
            if (!UUID.fromString(product).toString().equals(item.get("Id").getAsString())
                    || !"PersonaDurable".equals(item.get("ContentType").getAsString()))
                throw new IOException("The catalog returned a different emote product");
            final var properties = item.getAsJsonObject("DisplayProperties");
            if (!"persona_emote".equals(properties.get("pieceType").getAsString()))
                throw new IOException("The catalog product is not an emote");
            for (final var entry : properties.getAsJsonArray("packIdentity")) {
                final var identity = entry.getAsJsonObject();
                if ("persona_piece".equals(identity.get("type").getAsString())
                        && UUID.fromString(pack)
                                .toString()
                                .equals(identity.get("uuid").getAsString())) return;
            }
            throw new IOException("The catalog returned a different emote pack");
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid Bedrock emote catalog metadata", invalid);
        }
    }

    public static EmotePack read(final String packId, final Map<String, byte[]> files) throws IOException {
        try {
            EmotePack result = null;
            for (final var file : files.entrySet()) {
                if (!file.getKey().endsWith(".meta.json")) continue;
                final var metadata =
                        JsonParser.parseString(new String(file.getValue(), StandardCharsets.UTF_8))
                                .getAsJsonObject();
                if (!"persona_emote".equals(metadata.get("piece_type").getAsString())) continue;
                if (result != null) throw new IOException("The emote pack has ambiguous metadata");
                final var sources = metadata.getAsJsonArray("animation_sources");
                if (sources == null || sources.isEmpty())
                    throw new IOException("The emote has no animation sources");
                // Bedrock 1.26.51.1 selects the first declared source for an emote.
                final var source = sources.get(0).getAsJsonObject();
                final String path = source.get("animationFile").getAsString();
                final byte[] bytes = files.get(path);
                if (bytes == null || bytes.length > 2 * 1024 * 1024)
                    throw new IOException("The emote animation file is missing or too large");
                final var definitions =
                        JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                                .getAsJsonObject()
                                .getAsJsonObject("animations");
                final var animation = definitions.getAsJsonObject(source.get("name").getAsString());
                if (animation == null) throw new IOException("The emote animation name is missing");
                result =
                        new EmotePack(
                                UUID.fromString(packId),
                                animation,
                                BedrockEmoteMessages.read(files));
            }
            if (result == null) throw new IOException("The pack has no emote animation");
            return result;
        } catch (RuntimeException e) {
            throw new IOException("Invalid Bedrock emote metadata", e);
        }
    }
}
