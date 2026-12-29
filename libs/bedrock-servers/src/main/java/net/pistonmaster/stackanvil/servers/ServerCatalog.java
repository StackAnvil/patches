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

package net.pistonmaster.stackanvil.servers;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ServerCatalog {

    private ServerCatalog() {
    }

    public static Map<String, Integer> parsePlayerCounts(final JsonObject response) throws IOException {
        final JsonArray entries = array(response, "result");
        if (entries == null) {
            throw new IOException("Bedrock player counts response has no entries");
        }
        final Map<String, Integer> counts = new HashMap<>();
        for (final JsonElement element : entries) {
            if (element.isJsonObject()) {
                final JsonObject item = element.getAsJsonObject();
                final String id = string(item, "experienceId");
                final int count = number(item, "playerCount", -1);
                if (!id.isBlank() && count >= 0) {
                    counts.put(id, count);
                }
            }
        }
        return Map.copyOf(counts);
    }

    public static JoinAddress parseJoin(final JsonObject response, String jsonRpc, String httpProtocol, String defaultProtocol) throws IOException {
        final JsonObject data = object(response, "result");
        final String protocol = string(data, "networkProtocol");
        if (protocol.equalsIgnoreCase(jsonRpc)) {
            final String id = string(data, "netherNetId");
            if (id.isBlank()) throw new IOException("Bedrock experience returned no usable NetherNet ID");
            return new JoinAddress(id, protocol);
        }
        final boolean http = protocol.equalsIgnoreCase(httpProtocol);
        if (!protocol.isBlank() && !protocol.equalsIgnoreCase(defaultProtocol) && !http) {
            throw new IOException("Bedrock experience returned an unsupported transport");
        }
        final String host = string(data, "ipV4Address");
        final int port = data == null ? 0 : number(data, "port", 0);
        if (host.isBlank() || port < 1 || port > 65535) {
            throw new IOException("Bedrock experience returned no usable server address");
        }
        return new JoinAddress((http ? "nethernet://" : "") + host + ':' + port, protocol);
    }

    public static List<Server> parse(final JsonObject response, final int defaultPort) throws IOException {
        final JsonArray items = array(object(response, "data"), "Items");
        if (items == null) {
            throw new IOException("Bedrock catalog response has no server items");
        }
        final List<Server> servers = new ArrayList<>();
        for (final JsonElement item : items) {
            if (!item.isJsonObject()) {
                continue;
            }
            final JsonObject source = item.getAsJsonObject();
            final JsonObject properties = object(source, "DisplayProperties");
            final String id = string(source, "Id");
            final String name = localized(object(source, "Title"));
            if (id.isBlank() || name.isBlank() || properties == null) {
                continue;
            }
            final Map<String, String> images = new HashMap<>();
            final JsonArray imageEntries = array(source, "Images");
            if (imageEntries != null) {
                for (final JsonElement image : imageEntries) {
                    if (image.isJsonObject()) {
                        final JsonObject data = image.getAsJsonObject();
                        images.putIfAbsent(string(data, "Tag").toLowerCase(Locale.ROOT), string(data, "Url"));
                    }
                }
            }
            final List<Activity> activities = new ArrayList<>();
            final JsonArray games = array(properties, "availableGames");
            if (games != null) {
                for (final JsonElement game : games) {
                    if (game.isJsonObject()) {
                        final JsonObject data = game.getAsJsonObject();
                        activities.add(new Activity(string(data, "title"), string(data, "subtitle"),
                            string(data, "description"), images.getOrDefault(string(data, "imageTag").toLowerCase(Locale.ROOT), "")));
                    }
                }
            }
            final String experienceId = string(properties, "experienceId");
            final int port = properties.has("port") ? number(properties, "port", 0) : defaultPort;
            final String target = experienceId.isBlank() ? id : experienceId;
            servers.add(new Server(id, target,
                name, localized(object(source, "Description")), string(properties, "creatorName"),
                string(properties, "url"), port,
                string(properties, "newsTitle"), string(properties, "news"),
                images.getOrDefault("icon", images.getOrDefault("thumbnail", "")),
                images.getOrDefault("banner", ""), List.copyOf(activities), promotion(object(properties, "promotion"), target)));
        }
        return List.copyOf(servers);
    }

    private static JsonObject object(final JsonObject source, final String key) {
        final JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private static JsonArray array(final JsonObject source, final String key) {
        final JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : null;
    }

    private static String string(final JsonObject source, final String key) {
        final JsonElement value = source == null ? null : source.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static int number(final JsonObject source, final String key, final int fallback) {
        final JsonElement value = source.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException invalid) {
            return fallback;
        }
    }

    private static String localized(final JsonObject translations) {
        if (translations == null) {
            return "";
        }
        final String locale = Locale.getDefault().toString();
        for (final String key : List.of(locale, locale.replace('_', '-'), "neutral", "NEUTRAL", "en_US", "en-US")) {
            final String text = string(translations, key);
            if (!text.isBlank()) {
                return text;
            }
        }
        return "";
    }

    private static Promotion promotion(final JsonObject data, final String target) {
        if (data == null || !"connect".equals(string(data, "buttonActionType"))
                || !target.equals(string(data, "buttonActionUri"))) {
            return null;
        }
        return new Promotion(string(data, "badgeImageUri"), string(data, "caption"),
            string(data, "buttonText"), number(data, "promotionRank", Integer.MAX_VALUE));
    }

    public static List<Server> promotions(final List<Server> servers) {
        return servers.stream().filter(server -> server.promotion() != null)
            .sorted(Comparator.comparingInt(server -> server.promotion().rank())).toList();
    }

    public record Promotion(String badge, String caption, String buttonText, int rank) { }

    public record Server(String id, String experienceId, String name, String description, String creator, String host, int port,
                         String newsTitle, String news, String icon, String banner,
                         List<Activity> activities, Promotion promotion) {

        public boolean hasAddress() {
            return !this.host.isBlank() && this.port > 0 && this.port <= 65535;
        }

        public String address() {
            return this.host + ':' + this.port;
        }
    }

    public record Activity(String title, String subtitle, String description, String image) {
    }

    public record JoinAddress(String address, String networkProtocol) { }
}
