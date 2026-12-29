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

package net.pistonmaster.stackanvil.marketplace;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Downloads account-owned classic packs through the native Store and receipt flow. */
public final class OwnedSkinPacks {
    private static final URI PAGE =
            URI.create(
                    "https://store.mktpl.minecraft-services.net/api/v2.0/layout/pages/MultiItemPage_PersonaSkinSelector");

    @FunctionalInterface
    public interface Authorization {
        String get() throws IOException;
    }

    private OwnedSkinPacks() {}

    public static CompletableFuture<List<Item>> list(final Authorization authorization) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final byte[] response =
                                MarketplaceCatalog.request(
                                        HttpRequest.newBuilder(PAGE)
                                                .header(
                                                        "Authorization",
                                                        authorization.get())
                                                .header("Content-Type", "application/json")
                                                .header("Accept", "application/json")
                                                .POST(
                                                        HttpRequest.BodyPublishers.ofString(
                                                                "{\"entitlements\":[],\"inventoryVersion\":\"\",\"listVersion\":\"\"}")),
                                        2 * 1024 * 1024);
                        return parse(
                                JsonParser.parseString(new String(response, StandardCharsets.UTF_8))
                                        .getAsJsonObject());
                    } catch (Exception e) {
                        throw new CompletionException(e);
                    }
                });
    }

    public static List<Item> parse(final JsonObject response) throws IOException {
        if (!response.has("result") || !response.get("result").isJsonObject())
            throw new IOException("The Store returned an invalid skin-pack page");
        final Map<String, Item> items = new LinkedHashMap<>();
        collect(response.getAsJsonObject("result"), items);
        return List.copyOf(items.values());
    }

    private static void collect(final JsonElement element, final Map<String, Item> items)
            throws IOException {
        if (element.isJsonArray()) {
            for (final var child : element.getAsJsonArray()) collect(child, items);
        } else if (element.isJsonObject()) {
            final var object = element.getAsJsonObject();
            final String ownership = string(object, "ownership");
            if (("Owned".equalsIgnoreCase(ownership) || "Purchased".equalsIgnoreCase(ownership))
                    && object.has("packIdentity")
                    && object.get("packIdentity").isJsonArray()) {
                for (final var identity : object.getAsJsonArray("packIdentity")) {
                    if (!identity.isJsonObject()) continue;
                    final var pack = identity.getAsJsonObject();
                    if (!"skinpack".equals(string(pack, "type"))) continue;
                    try {
                        final String product = UUID.fromString(string(object, "id")).toString();
                        final String id = UUID.fromString(string(pack, "uuid")).toString();
                        final var item =
                                new Item(
                                        product,
                                        id,
                                        string(pack, "version"),
                                        string(object, "title"),
                                        string(object, "creatorName"));
                        items.putIfAbsent(id, item);
                    } catch (IllegalArgumentException e) {
                        throw new IOException(
                                "The Store returned an invalid skin-pack identity", e);
                    }
                }
            }
            for (final var entry : object.entrySet()) collect(entry.getValue(), items);
        }
    }

    public static void validatePublished(final Item selected, final JsonObject item) throws IOException {
        if (!selected.productId().equals(string(item, "Id")))
            throw new IOException("The skin-pack product changed. Refresh the pack list");
        final var properties = item.getAsJsonObject("DisplayProperties");
        if (properties != null
                && properties.has("packIdentity")
                && properties.get("packIdentity").isJsonArray()) {
            for (final var element : properties.getAsJsonArray("packIdentity")) {
                if (!element.isJsonObject()) continue;
                final var identity = element.getAsJsonObject();
                if ("skinpack".equals(string(identity, "type"))
                        && selected.packId().equals(string(identity, "uuid"))
                        && selected.version().equals(string(identity, "version"))) return;
            }
        }
        throw new IOException("The skin-pack identity or version changed. Refresh the pack list");
    }

    private static String string(final JsonObject object, final String key) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsString()
                : "";
    }

    public record Item(
            String productId, String packId, String version, String name, String creator) {}
}
