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

package net.pistonmaster.stackanvil.party;

import net.pistonmaster.stackanvil.social.BedrockPartyDestination;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;



import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Minecraft Bedrock party REST operations. Chat uses the separate signaling connection. */
public final class PartyService {

    private static final URI MULTIPLAYER =
            URI.create("https://secondary.multiplayer.minecraft-services.net/api/v1.0/");
    private static final URI PLAYFAB = URI.create("https://20ca2.playfabapi.com/Lobby/GetLobby");
    private static final URI PLAYFAB_UPDATE =
            URI.create("https://20ca2.playfabapi.com/Lobby/UpdateLobby");
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static volatile long generation;
    private static volatile Party current;
    private static volatile PartyAccount currentAccount;
    private static volatile BedrockPartyChat chat;
    private PartyService() {}

    public static Party current(final PartyAccount account) {
        return account.equals(currentAccount) ? current : null;
    }

    public static List<BedrockPartyChat.Message> messages(final PartyAccount account) {
        final BedrockPartyChat active = account.equals(currentAccount) ? chat : null;
        return active == null ? List.of() : active.messages();
    }

    public static boolean chatConnected(final PartyAccount account) {
        final BedrockPartyChat active = account.equals(currentAccount) ? chat : null;
        return active != null && active.connected();
    }

    public static CompletableFuture<List<Party>> findJoinable(final PartyAccount account) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final JsonObject body = new JsonObject();
                        body.addProperty(
                                "xboxToken", account.searchAuthorization());
                        body.addProperty("maxResults", 50);
                        body.addProperty("includeFullParties", false);
                        final JsonObject response =
                                partyRequest(account, "party/findJoinable", body);
                        final JsonArray results = array(response, "result");
                        final List<Party> parties = new ArrayList<>();
                        for (final JsonElement element : results) {
                            if (element.isJsonObject()) {
                                parties.add(parseParty(element.getAsJsonObject()));
                            }
                        }
                        return List.copyOf(parties);
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not find Bedrock parties", exception);
                    }
                });
    }

    public static CompletableFuture<Party> create(
            final PartyAccount account, final boolean open) {
        final long expectedGeneration = generation;
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final JsonObject body = new JsonObject();
                        body.add("memberData", memberData(account));
                        body.addProperty("privacy", open ? "open" : "closed");
                        body.addProperty("restrictInvitesToLeader", false);
                        return enter(
                                account,
                                result(partyRequest(account, "party/create", body)),
                                expectedGeneration);
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not create Bedrock party", exception);
                    }
                });
    }

    public static CompletableFuture<Party> join(
            final PartyAccount account, final String partyId) {
        final long expectedGeneration = generation;
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final JsonObject body = new JsonObject();
                        body.addProperty(
                                "xboxToken",
                                account.xboxAuthorization());
                        body.add("memberData", memberData(account));
                        return enter(
                                account,
                                result(
                                        partyRequest(
                                                account,
                                                "party/" + partyId(partyId) + "/join",
                                                body)),
                                expectedGeneration);
                    } catch (Exception exception) {
                        throw new IllegalStateException("Could not join Bedrock party", exception);
                    }
                });
    }

    public static CompletableFuture<Party> acceptInvite(
            final PartyAccount account, final String partyId, final String connectionString) {
        final long expectedGeneration = generation;
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final JsonObject body = new JsonObject();
                        body.addProperty("connectionString", connectionString);
                        body.add("memberData", memberData(account));
                        return enter(
                                account,
                                result(
                                        partyRequest(
                                                account,
                                                "party/" + partyId(partyId) + "/invite/accept",
                                                body)),
                                expectedGeneration);
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not accept Bedrock party invitation", exception);
                    }
                });
    }

    public static CompletableFuture<Void> ignoreInvite(
            final PartyAccount account, final String partyId) {
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        partyRequest(account, "party/" + partyId(partyId) + "/invite/ignore", null);
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not ignore Bedrock party invitation", exception);
                    }
                });
    }

    public static CompletableFuture<Void> invite(
            final PartyAccount account, final String xuid) {
        return mutate(account, "invite", xuid, false);
    }

    public static CompletableFuture<Void> promote(
            final PartyAccount account, final String xuid) {
        return mutate(account, "setLeader", xuid, false);
    }

    public static CompletableFuture<Void> remove(
            final PartyAccount account, final String xuid) {
        return mutate(account, "remove", xuid, false);
    }

    private static CompletableFuture<Void> mutate(
            final PartyAccount account,
            final String operation,
            final String xuid,
            final boolean preventRejoin) {
        final long expectedGeneration = generation;
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        if (!xuid.matches("[0-9]+")) {
                            throw new IOException("Invalid Xbox user ID");
                        }
                        final Party party = requireCurrent(account);
                        final JsonObject body = new JsonObject();
                        body.addProperty("playerId", xuid);
                        if (operation.equals("invite")) {
                            body.addProperty(
                                    "xboxToken",
                                    account.xboxAuthorization());
                        } else if (operation.equals("remove")) {
                            body.addProperty("preventRejoin", preventRejoin);
                        }
                        partyRequest(
                                account, "party/" + partyId(party.id()) + "/" + operation, body);
                        if (operation.equals("setLeader")) {
                            synchronized (PartyService.class) {
                                final Party active = current(account);
                                if (generation == expectedGeneration
                                        && active != null
                                        && active.id().equals(party.id())) {
                                    current =
                                            new Party(
                                                    active.id(),
                                                    active.connectionString(),
                                                    active.open(),
                                                    active.maxPlayers(),
                                                    xuid,
                                                    active.members(),
                                                    active.destination());
                                }
                            }
                        }
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not " + operation + " Bedrock party member", exception);
                    }
                });
    }

    public static CompletableFuture<Void> leave(final PartyAccount account) {
        final long expectedGeneration = generation;
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        final Party party = requireCurrent(account);
                        partyRequest(account, "party/" + partyId(party.id()) + "/leave", null);
                        synchronized (PartyService.class) {
                            if (generation == expectedGeneration
                                    && account.equals(currentAccount)
                                    && current != null
                                    && current.id().equals(party.id())) {
                                reset();
                            }
                        }
                    } catch (Exception exception) {
                        throw new IllegalStateException("Could not leave Bedrock party", exception);
                    }
                });
    }

    public static CompletableFuture<Party> refresh(final PartyAccount account) {
        final long expectedGeneration = generation;
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final Party previous = requireCurrent(account);
                        final Party updated = readLobby(account, previous);
                        updateCurrent(account, previous, updated, expectedGeneration);
                        return updated;
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not refresh Bedrock party", exception);
                    }
                });
    }

    public static CompletableFuture<Party> setPrivacy(
            final PartyAccount account, final boolean open) {
        final long expectedGeneration = generation;
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        final Party party = requireCurrent(account);
                        final JsonObject body = new JsonObject();
                        body.addProperty("LobbyId", party.id());
                        body.addProperty("AccessPolicy", open ? "Public" : "Private");
                        final HttpRequest request = playFabRequest(account, PLAYFAB_UPDATE, body);
                        send(account, "Bedrock party privacy", request);
                        final Party updated = readLobby(account, party);
                        updateCurrent(account, party, updated, expectedGeneration);
                        return updated;
                    } catch (Exception exception) {
                        throw new IllegalStateException(
                                "Could not change Bedrock party privacy", exception);
                    }
                });
    }

    private static Party readLobby(final PartyAccount account, final Party previous)
            throws Exception {
        final JsonObject body = new JsonObject();
        body.addProperty("LobbyId", previous.id());
        final HttpRequest request = playFabRequest(account, PLAYFAB, body);
        final JsonObject lobby =
                object(object(send(account, "Bedrock party members", request), "data"), "Lobby");
        if (lobby.isEmpty()) {
            throw new IOException("PlayFab returned no lobby details");
        }
        final String ownerEntityId = string(object(lobby, "Owner"), "Id");
        final List<Member> members = new ArrayList<>();
        String leaderXuid = previous.leaderXuid();
        for (final JsonElement element : array(lobby, "Members")) {
            if (!element.isJsonObject()) {
                continue;
            }
            final JsonObject member = element.getAsJsonObject();
            final String xuid = string(object(member, "MemberData"), "Xuid");
            if (!xuid.isBlank()) {
                members.add(new Member(xuid, ""));
                if (ownerEntityId.equals(string(object(member, "MemberEntity"), "Id"))) {
                    leaderXuid = xuid;
                }
            }
        }
        final String access = string(lobby, "AccessPolicy");
        final boolean open = access.isBlank() ? previous.open() : "Public".equalsIgnoreCase(access);
        return new Party(
                previous.id(),
                previous.connectionString(),
                open,
                number(lobby, "MaxPlayers", previous.maxPlayers()),
                leaderXuid,
                List.copyOf(members),
                BedrockPartyDestination.parse(object(lobby, "LobbyData")));
    }

    private static HttpRequest playFabRequest(
            final PartyAccount account, final URI endpoint, final JsonObject body)
            throws IOException {
        return HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(15))
                .header(
                        "X-EntityToken",
                        account.entityToken())
                .header("X-PlayFabSDK", "PlayFabMultiplayerSDK.WinGameCore-1.8.0")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
    }

    public static CompletableFuture<Void> sendChat(
            final PartyAccount account, final String message) {
        final BedrockPartyChat active = account.equals(currentAccount) ? chat : null;
        return active == null
                ? CompletableFuture.failedFuture(
                        new IllegalStateException("Party chat is not connected"))
                : active.send(message);
    }

    public static synchronized void reset() {
        generation++;
        final BedrockPartyChat oldChat = chat;
        chat = null;
        current = null;
        currentAccount = null;
        if (oldChat != null) {
            oldChat.close();
        }
    }

    private static Party enter(
            final PartyAccount account, final JsonObject data, final long expectedGeneration)
            throws IOException {
        final Party party = parseParty(data);
        if (party.id().isBlank()) {
            throw new IOException("Party service did not return a party ID");
        }
        final BedrockPartyChat joinedChat;
        synchronized (PartyService.class) {
            if (generation != expectedGeneration)
                throw new IOException("Account or party changed while joining");
            generation++;
            if (chat != null) chat.close();
            current = party;
            currentAccount = account;
            joinedChat = new BedrockPartyChat(account, party.id());
            chat = joinedChat;
        }
        joinedChat
                .connect()
                .exceptionally(
                        error -> {
                            System.getLogger("bedrock-party").log(System.Logger.Level.ERROR, "Failed to connect Bedrock party chat", error);
                            return null;
                        });
        try {
            final Party loaded = readLobby(account, party);
            synchronized (PartyService.class) {
                if (account.equals(currentAccount) && chat == joinedChat) current = loaded;
            }
            return loaded;
        } catch (Exception exception) {
            System.getLogger("bedrock-party").log(System.Logger.Level.WARNING, "Party joined, but member details are unavailable", exception);
            return party;
        }
    }

    private static synchronized void updateCurrent(
            final PartyAccount account,
            final Party previous,
            final Party updated,
            final long expectedGeneration) {
        if (generation == expectedGeneration
                && account.equals(currentAccount)
                && current != null
                && current.id().equals(previous.id())) {
            current = updated;
        }
    }

    private static Party requireCurrent(final PartyAccount account) {
        final Party party = current(account);
        if (party == null) {
            throw new IllegalStateException("No active Bedrock party");
        }
        return party;
    }

    private static JsonObject memberData(final PartyAccount account) {
        final JsonObject data = new JsonObject();
        data.addProperty("clientVersion", account.clientVersion());
        return data;
    }

    private static String partyId(final String value) throws IOException {
        if (!value.matches("[A-Za-z0-9.-]{1,100}")) {
            throw new IOException("Invalid party ID");
        }
        return value;
    }

    public static CompletableFuture<Void> setDestination(
            final PartyAccount account, final BedrockPartyDestination destination) {
        final Party expected = requireCurrent(account);
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        final Party active = requireCurrent(account);
                        if (!active.id().equals(expected.id()))
                            throw new IllegalStateException(
                                    "Party changed before travel was published");
                        if (!active.leaderXuid()
                                .equals(account.xuid()))
                            throw new IllegalStateException(
                                    "Only the party host can publish travel");
                        final String path = "party/" + partyId(expected.id()) + "/destination";
                        if (destination == null) {
                            partyRequest(account, "DELETE", path, null);
                            return;
                        }
                        final JsonObject body = new JsonObject();
                        body.addProperty("destinationScanText", destination.name());
                        body.addProperty("intent", destination.intent().name());
                        if (!destination.cookie().isBlank())
                            body.addProperty("cookie", destination.cookie());
                        final String kind;
                        switch (destination.type()) {
                            case Realm -> {
                                kind = "realms";
                                body.addProperty("realmId", Long.parseLong(destination.id()));
                            }
                            case External -> {
                                kind = "external";
                                body.addProperty("serverAddress", destination.id());
                                body.addProperty("port", destination.port());
                                body.addProperty(
                                        "addressType",
                                        destination.id().contains(":")
                                                ? "IPv6"
                                                : destination.id().matches("[0-9.]+")
                                                        ? "IPv4"
                                                        : "Hostname");
                            }
                            case P2P -> {
                                kind = "p2p";
                                body.addProperty("xblSessionHandleId", destination.id());
                            }
                            default ->
                                    throw new IllegalArgumentException(
                                            "Gathering destinations are managed by the gathering service");
                        }
                        partyRequest(account, "POST", path + "/" + kind, body);
                    } catch (Exception exception) {
                        throw new CompletionException(exception);
                    }
                });
    }

    private static JsonObject partyRequest(
            final PartyAccount account, final String path, final JsonObject body)
            throws IOException, InterruptedException {
        return partyRequest(account, "POST", path, body);
    }

    private static JsonObject partyRequest(
            final PartyAccount account,
            final String method,
            final String path,
            final JsonObject body)
            throws IOException, InterruptedException {
        final HttpRequest.Builder builder =
                HttpRequest.newBuilder(MULTIPLAYER.resolve(path))
                        .version(HttpClient.Version.HTTP_1_1)
                        .timeout(Duration.ofSeconds(15))
                        .header(
                                "Authorization",
                                account.minecraftAuthorization())
                        .header("Accept", "application/json")
                        .header("session-id", UUID.randomUUID().toString());
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
        }
        return send(account, "Bedrock party request", builder.build());
    }

    private static JsonObject send(final PartyAccount account, final String operation, final HttpRequest request)
            throws IOException, InterruptedException {
        final HttpResponse<String> response =
                HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw account.failure(operation, response);
        }
        if (response.body() == null || response.body().isBlank()) {
            return new JsonObject();
        }
        try {
            return JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (RuntimeException exception) {
            throw new IOException(operation + " returned invalid JSON", exception);
        }
    }

    public static Party parseParty(final JsonObject data) {
        final JsonObject leader = object(data, "leader");
        final List<Member> members = new ArrayList<>();
        for (final JsonElement element : array(data, "members")) {
            if (element.isJsonObject()) {
                final JsonObject member = element.getAsJsonObject();
                final String xuid = string(member, "xuid");
                if (!xuid.isBlank()) {
                    members.add(new Member(xuid, ""));
                }
            }
        }
        return new Party(
                string(data, "id"),
                string(data, "connectionString"),
                "Open".equalsIgnoreCase(string(data, "privacy")),
                number(data, "maxPlayers", 15),
                string(leader, "xuid"),
                List.copyOf(members),
                null);
    }

    private static JsonObject result(final JsonObject data) {
        return object(data, "result");
    }

    private static JsonObject object(final JsonObject data, final String key) {
        return data.has(key) && data.get(key).isJsonObject()
                ? data.getAsJsonObject(key)
                : new JsonObject();
    }

    private static JsonArray array(final JsonObject data, final String key) {
        return data.has(key) && data.get(key).isJsonArray()
                ? data.getAsJsonArray(key)
                : new JsonArray();
    }

    private static String string(final JsonObject data, final String key) {
        return data.has(key) && data.get(key).isJsonPrimitive() ? data.get(key).getAsString() : "";
    }

    private static int number(final JsonObject data, final String key, final int fallback) {
        return data.has(key)
                        && data.get(key).isJsonPrimitive()
                        && data.get(key).getAsJsonPrimitive().isNumber()
                ? data.get(key).getAsInt()
                : fallback;
    }

    public record Member(String xuid, String name) {}

    public record Party(
            String id,
            String connectionString,
            boolean open,
            int maxPlayers,
            String leaderXuid,
            List<Member> members,
            BedrockPartyDestination destination) {}
}
