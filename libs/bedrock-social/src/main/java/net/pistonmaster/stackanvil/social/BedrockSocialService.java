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

package net.pistonmaster.stackanvil.social;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;

public final class BedrockSocialService {

    private static final URI PEOPLE = URI.create("https://peoplehub.xboxlive.com/users/me/people/");
    private static final URI SOCIAL = URI.create("https://social.xboxlive.com/users/me/people/friends/v2/");
    private static final URI FAVORITES = URI.create("https://social.xboxlive.com/users/me/people/favorites/xuids");
    private static final URI PROFILES = URI.create("https://profile.xboxlive.com/users/batch/profile/settings");
    private static final String DECORATIONS = "/decoration/bio,detail,multiplayerSummary,preferredColor,presenceDetail";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public static CompletableFuture<List<SocialUser>> friends(final SocialAccount account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return users(account, PEOPLE.resolve("friends" + DECORATIONS), account.authorization());
            } catch (Exception exception) {
                throw new IllegalStateException("Could not load Xbox friends", exception);
            }
        });
    }

    public static CompletableFuture<FriendRequests> requests(final SocialAccount account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final String token = account.authorization();
                return new FriendRequests(
                    users(account, PEOPLE.resolve("friendRequests(received)" + DECORATIONS), token),
                    users(account, PEOPLE.resolve("friendRequests(sent)" + DECORATIONS), token)
                );
            } catch (Exception exception) {
                throw new IllegalStateException("Could not load Xbox friend requests", exception);
            }
        });
    }

    public static CompletableFuture<List<SocialUser>> search(final SocialAccount account, final String query) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
                final URI uri = PEOPLE.resolve("search/decoration/detail,preferredColor?q=" + encoded);
                return users(account, uri, account.authorization());
            } catch (Exception exception) {
                throw new IllegalStateException("Could not search Xbox players", exception);
            }
        });
    }

    public static CompletableFuture<SocialUser> profile(
            final SocialAccount account, final String xuid) {
        if (!xuid.matches("[0-9]{1,20}")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid Xbox player"));
        }
        return list(account, "xuids(" + xuid + ")", "Could not load Xbox profile")
                .thenApply(
                        users ->
                                users.stream()
                                        .filter(user -> user.xuid().equals(xuid))
                                        .findFirst()
                                        .orElseThrow(
                                                () ->
                                                        new IllegalStateException(
                                                                "Xbox profile is unavailable")));
    }

    public static CompletableFuture<List<SocialUser>> profiles(
            final SocialAccount account, final List<String> ids) {
        final List<String> valid =
                ids.stream().filter(id -> id.matches("[0-9]{1,20}")).distinct().toList();
        if (valid.size() > 100)
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Request at most 100 Xbox profiles"));
        if (valid.isEmpty()) return CompletableFuture.completedFuture(List.of());
        return list(
                account, "xuids(" + String.join(",", valid) + ")", "Could not load Xbox profiles");
    }

    public static CompletableFuture<List<SocialUser>> recommendations(
            final SocialAccount account) {
        return list(account, "recommendations", "Could not load recommended players");
    }

    public static CompletableFuture<List<SocialUser>> recentPlayers(final SocialAccount account) {
        return list(account, "recentplayers", "Could not load recent players");
    }

    public static CompletableFuture<List<SocialUser>> followers(final SocialAccount account) {
        return list(account, "followers", "Could not load Xbox followers");
    }

    private static CompletableFuture<List<SocialUser>> list(final SocialAccount account, final String path, final String error) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return users(account, PEOPLE.resolve(path + DECORATIONS), account.authorization());
            } catch (Exception exception) {
                throw new IllegalStateException(error, exception);
            }
        });
    }

    public static CompletableFuture<Void> updateFavorite(final SocialAccount account, final String xuid, final boolean add) {
        if (!xuid.matches("[0-9]+")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Xbox user ID"));
        }
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        final JsonObject body = new JsonObject();
                        final JsonArray xuids = new JsonArray();
                        xuids.add(xuid);
                        body.add("xuids", xuids);
                        final HttpRequest request =
                                HttpRequest.newBuilder(
                                                URI.create(
                                                        FAVORITES
                                                                + "?method="
                                                                + (add ? "add" : "remove")))
                                        .version(HttpClient.Version.HTTP_1_1)
                                        .timeout(Duration.ofSeconds(15))
                                        .header(
                                                "Authorization",
                                                account.authorization())
                                        .header("X-Xbl-Contract-Version", "1")
                                        .header("Content-Type", "application/json")
                                        .header("Accept", "application/json")
                                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                                        .build();
                        final HttpResponse<String> response =
                                HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                        if (response.statusCode() / 100 != 2) {
                            throw account.failure("Xbox favorite update", response);
                        }
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not update Xbox favorite", exception);
                    }
                });
    }

    /** Resolve party members who are not on the current user's friends list. */
    public static CompletableFuture<Map<String, String>> profileNames(final SocialAccount account,
                                                                     final List<String> xuids) {
        if (xuids.isEmpty()) {
            return CompletableFuture.completedFuture(Map.of());
        }
        if (xuids.size() > 100 || xuids.stream().anyMatch(xuid -> !xuid.matches("[0-9]+"))) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Xbox profile IDs"));
        }
        return CompletableFuture.supplyAsync(() -> {
            try {
                final JsonObject body = new JsonObject();
                final JsonArray userIds = new JsonArray();
                xuids.forEach(userIds::add);
                body.add("userIds", userIds);
                final JsonArray settings = new JsonArray();
                settings.add("GameDisplayName");
                settings.add("Gamertag");
                settings.add("GameDisplayPicRaw");
                settings.add("AppDisplayPicRaw");
                body.add("settings", settings);
                final HttpRequest request = HttpRequest.newBuilder(PROFILES)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", account.authorization())
                    .header("X-Xbl-Contract-Version", "2")
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
                final HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 != 2) {
                    throw account.failure("Xbox profile lookup", response);
                }
                final JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject();
                final Map<String, String> names = new HashMap<>();
                for (final JsonElement element : data.getAsJsonArray("profileUsers")) {
                    final JsonObject profile = element.getAsJsonObject();
                    String displayName = "";
                    String gamertag = "";
                    String picture = null;
                    String appPicture = null;
                    for (final JsonElement settingElement : profile.getAsJsonArray("settings")) {
                        final JsonObject setting = settingElement.getAsJsonObject();
                        if ("GameDisplayName".equals(string(setting, "id"))) {
                            displayName = string(setting, "value");
                        } else if ("Gamertag".equals(string(setting, "id"))) {
                            gamertag = string(setting, "value");
                        } else if ("GameDisplayPicRaw".equals(string(setting, "id"))) {
                            picture = string(setting, "value");
                        } else if ("AppDisplayPicRaw".equals(string(setting, "id"))) {
                            appPicture = string(setting, "value");
                        }
                    }
                    if (appPicture != null && (picture == null || picture.isBlank())) {
                        picture = appPicture;
                    }
                    if (picture != null) {
                        account.remember(string(profile, "id"), picture);
                    }
                    final String name = displayName.isBlank() ? gamertag : displayName;
                    if (!name.isBlank()) {
                        account.rememberName(string(profile, "id"), gamertag.isBlank() ? name : gamertag);
                        names.put(string(profile, "id"), name);
                    }
                }
                return Map.copyOf(names);
            } catch (Exception exception) {
                throw new IllegalStateException("Could not load Xbox party profiles", exception);
            }
        });
    }

    public static CompletableFuture<Void> updateFriend(final SocialAccount account, final String xuid, final boolean add) {
        if (!xuid.matches("[0-9]+")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Xbox user ID"));
        }
        return CompletableFuture.runAsync(() -> {
            try {
                final URI uri = SOCIAL.resolve("xuid(" + xuid + ")" + (add ? "" : "?deleteRelationships=friends"));
                final HttpRequest request = HttpRequest.newBuilder(uri)
                    // Xbox requires Content-Length: 0 here; Java's HTTP/2 request omits it and receives 411
                    .version(HttpClient.Version.HTTP_1_1)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", account.authorization())
                    .header("X-Xbl-Contract-Version", "3")
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .method(add ? "PUT" : "DELETE", HttpRequest.BodyPublishers.noBody())
                    .build();
                final HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() / 100 != 2) {
                    throw account.failure("Xbox friend update", response);
                }
            } catch (Exception exception) {
                throw new IllegalStateException("Could not update Xbox friend", exception);
            }
        });
    }

    private static List<SocialUser> users(final SocialAccount account, final URI uri, final String token) throws IOException, InterruptedException {
        final HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(15))
            .header("Authorization", token)
            .header("X-Xbl-Contract-Version", "7")
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .GET().build();
        final HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw account.failure("Xbox people request", response);
        }
        return parsePeople(account, JsonParser.parseString(response.body()).getAsJsonObject());
    }

    public static List<SocialUser> parsePeople(final SocialAccount account, final JsonObject data) throws IOException {
        final List<SocialUser> result = new ArrayList<>();
        if (!data.has("people") || !data.get("people").isJsonArray()) {
            throw new IOException("Xbox people response has no player list");
        }
        for (final JsonElement element : data.getAsJsonArray("people")) {
            final JsonObject user = element.getAsJsonObject();
            final String xuid = string(user, "xuid");
            if (xuid.isBlank()) {
                continue;
            }
            // Presence-only entries omit the picture. An explicit empty value removes it.
            if (user.has("displayPicRaw")) {
                account.remember(xuid, string(user, "displayPicRaw"));
            }
            final String gamertag = string(user, "uniqueModernGamertag").isBlank()
                ? string(user, "gamertag") : string(user, "uniqueModernGamertag");
            account.rememberName(xuid, gamertag);
            final JsonObject detail = user.has("detail") && user.get("detail").isJsonObject()
                ? user.getAsJsonObject("detail") : new JsonObject();
            result.add(new SocialUser(xuid, gamertag, string(user, "displayName"),
                "Online".equalsIgnoreCase(string(user, "presenceState")), string(user, "presenceText"),
                string(user, "gamerScore"), number(detail, "friendCount"), bool(user, "isFriend") || bool(detail, "friend"),
                bool(user, "isFriendRequestReceived") || bool(detail, "isFriendRequestReceived"),
                bool(user, "isFriendRequestSent") || bool(detail, "isFriendRequestSent"), bool(user, "isFavorite")));
        }
        return List.copyOf(result);
    }

    private static String string(final JsonObject object, final String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }

    private static boolean bool(final JsonObject object, final String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsBoolean();
    }

    private static int number(final JsonObject object, final String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isNumber()
            ? object.get(key).getAsInt() : -1;
    }

    public record FriendRequests(List<SocialUser> incoming, List<SocialUser> outgoing) {
    }

    public record SocialUser(String xuid, String gamertag, String displayName, boolean online, String presence,
                             String gamerScore, int friendCount, boolean friend, boolean incoming, boolean outgoing,
                             boolean favorite) {

        public String name() {
            return !this.displayName.isBlank() ? this.displayName : !this.gamertag.isBlank() ? this.gamertag : this.xuid;
        }

    }

}
