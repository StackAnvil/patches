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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/** Published products, pack lookup and bounded downloads from the Marketplace CDN. */
public final class MarketplaceCatalog {
    private static final URI CATALOG =
            URI.create("https://20ca2.playfabapi.com/Catalog/GetPublishedItem");
    public static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    public static final int MAX_PACK_BYTES = 32 * 1024 * 1024;
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private MarketplaceCatalog() {}

    public static JsonObject published(final String entityToken, final String product)
            throws IOException, InterruptedException {
        final JsonObject body = new JsonObject();
        body.addProperty("ItemId", UUID.fromString(product).toString());
        final JsonObject response =
                json(
                        request(
                                HttpRequest.newBuilder(CATALOG)
                                        .header(
                                                "X-EntityToken",
                                                entityToken)
                                        .header("Content-Type", "application/json")
                                        .POST(HttpRequest.BodyPublishers.ofString(body.toString())),
                                MAX_JSON_BYTES));
        return response.getAsJsonObject("data").getAsJsonObject("Item");
    }

    public static JsonObject searchPack(final String masterToken, final UUID pack)
            throws IOException, InterruptedException {
        final JsonObject body = new JsonObject();
        body.addProperty("Top", 2);
        body.addProperty(
                "Filter", "tags/any(t:t eq '" + pack + "') and contentType eq 'PersonaDurable'");
        // The target catalog search is visible through the master player token. The title-player
        // token used by GetPublishedItem returns an empty search, even for an existing product.
        return json(
                request(
                        HttpRequest.newBuilder(CATALOG.resolve("Search"))
                                .header(
                                        "X-EntityToken",
                                        masterToken)
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(body.toString())),
                        MAX_JSON_BYTES));
    }

    public static byte[] download(final JsonObject item, final String type) throws IOException, InterruptedException {
        URI download = null;
        for (final var element : item.getAsJsonArray("Contents")) {
            final var content = element.getAsJsonObject();
            if (type.equals(content.get("Type").getAsString())) {
                download = URI.create(content.get("Url").getAsString());
                break;
            }
        }
        validateDownload(download);
        return request(
                HttpRequest.newBuilder(download)
                        .header("User-Agent", "libhttpclient/1.0.0.0")
                        .header("Accept", "*/*")
                        .GET(),
                MAX_PACK_BYTES);
    }

    public static void validateDownload(final URI download) throws IOException {
        if (download == null
                || !"https".equalsIgnoreCase(download.getScheme())
                || download.getUserInfo() != null
                || download.getFragment() != null
                || (download.getPort() != -1 && download.getPort() != 443)
                || download.getHost() == null) {
            throw new IOException("The Marketplace catalog returned an invalid asset location");
        }
        final String host = download.getHost().toLowerCase(Locale.ROOT);
        if (!host.matches("xforgeassets[0-9]+\\.xboxlive\\.com")
                && !host.matches("content[0-9]+\\.prod\\.catalog\\.playfab\\.com")) {
            throw new IOException("The Marketplace catalog returned an invalid asset location");
        }
    }

    public static byte[] request(final HttpRequest.Builder builder, final int limit)
            throws IOException, InterruptedException {
        final var response =
                HTTP.send(
                        builder.timeout(Duration.ofSeconds(30)).build(),
                        HttpResponse.BodyHandlers.ofInputStream());
        try (final InputStream input = response.body()) {
            if (response.statusCode() / 100 != 2)
                throw new IOException(
                        "The Marketplace asset request failed: HTTP " + response.statusCode());
            return limited(input, limit);
        }
    }

    public static byte[] limited(final InputStream input, final int limit) throws IOException {
        final byte[] data = input.readNBytes(limit + 1);
        if (data.length > limit)
            throw new IOException("The Marketplace asset exceeds the size limit");
        return data;
    }

    public static JsonObject json(final byte[] bytes) throws IOException {
        if (bytes.length > MAX_JSON_BYTES)
            throw new IOException("The Marketplace metadata is too large");
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("The Marketplace metadata is invalid", e);
        }
    }

    public static long parseMinecoins(final JsonObject response) throws IOException {
        try {
            final JsonArray balances = response.getAsJsonObject("result").getAsJsonArray("virtualCurrencyBalances");
            Long minecoins = null;
            for (final var value : balances) {
                final JsonObject currency = value.getAsJsonObject();
                if (!"Minecoin".equals(currency.get("type").getAsString())) continue;
                final var amount = currency.get("amount");
                if (minecoins != null || amount == null || !amount.isJsonPrimitive()
                        || !amount.getAsJsonPrimitive().isNumber())
                    throw new IOException("The Marketplace returned an invalid Minecoin balance");
                minecoins = amount.getAsBigDecimal().longValueExact();
                if (minecoins < 0) throw new IOException("The Marketplace returned a negative Minecoin balance");
            }
            if (minecoins == null) throw new IOException("The Marketplace returned no Minecoin balance");
            return minecoins;
        } catch (RuntimeException e) {
            throw new IOException("The Marketplace returned an invalid Minecoin balance", e);
        }
    }
}
