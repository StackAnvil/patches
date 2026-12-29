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

import static net.pistonmaster.stackanvil.realms.BedrockRealmHttp.Endpoint.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** REST requests used by the Bedrock Realm Hub. The world list is provided by MinecraftAuth. */
public final class BedrockRealmHubService {

    private final BedrockRealmHttp.Transport transport;
    private final long realmId;

    public BedrockRealmHubService(final RealmAccount account, final long realmId) {
        this(realmId, BedrockRealmHttp.authenticated(account));
    }

    public BedrockRealmHubService(final long realmId, final BedrockRealmHttp.Transport transport) {
        this.transport = transport;
        this.realmId = realmId;
    }

    public CompletableFuture<JsonObject> world() {
        return request(REALMS, "GET", "worlds/" + this.realmId, null);
    }

    public CompletableFuture<JsonObject> storySettings() {
        return request(REALMS, "GET", "worlds/" + this.realmId + "/stories/settings", null);
    }

    public CompletableFuture<JsonObject> events() {
        return this.events("");
    }

    public CompletableFuture<JsonObject> events(final String before) {
        return request(
                MODERN,
                "GET",
                "worlds/"
                        + this.realmId
                        + "/stories?limit=50"
                        + (before.isBlank() ? "" : "&before=" + encode(before)),
                null);
    }

    public CompletableFuture<JsonObject> acknowledgeEvents(final JsonArray events) {
        final JsonObject acknowledgements = new JsonObject();
        for (final JsonElement value : events) {
            if (!value.isJsonObject()) continue;
            final JsonObject event = value.getAsJsonObject();
            final String id = BedrockRealmData.text(event, "id");
            final String timestamp = BedrockRealmData.text(event, "timestamp");
            if (!id.isBlank() && !timestamp.isBlank())
                acknowledgements.addProperty(identifier(id), timestamp);
        }
        if (acknowledgements.isEmpty()) return CompletableFuture.completedFuture(new JsonObject());
        return request(
                MODERN,
                "POST",
                "worlds/" + this.realmId + "/stories/acknowledge",
                acknowledgements);
    }

    public CompletableFuture<JsonObject> unreadEvents() {
        return request(MODERN, "GET", "worlds/" + this.realmId + "/stories?new=true", null);
    }

    public CompletableFuture<JsonObject> deleteStory(final String clubsPostId) {
        return request(
                MODERN,
                "DELETE",
                "worlds/"
                        + this.realmId
                        + "/stories/"
                        + identifier(clubsPostId)
                        + "?idType=clubsId",
                null);
    }

    public CompletableFuture<JsonObject> activity() {
        return request(MODERN, "GET", "worlds/" + this.realmId + "/stories/playeractivity", null);
    }

    public CompletableFuture<JsonObject> saveStorySettings(final JsonObject settings) {
        return request(REALMS, "POST", "worlds/" + this.realmId + "/stories/settings", settings);
    }

    public CompletableFuture<JsonObject> updateStorySetting(final String key, final boolean enabled) {
        if (!key.matches("notifications|autostories|coordinates|optInRequired|timeline|inGameChatMessages")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Realm story setting"));
        }
        final JsonObject body = new JsonObject();
        body.addProperty(key, enabled);
        return this.saveStorySettings(body);
    }

    public CompletableFuture<JsonObject> updateTimelineOptIn(final boolean enabled) {
        final JsonObject body = new JsonObject();
        body.addProperty("playerOptIn", enabled ? "OPT_IN" : "OPT_OUT");
        return this.saveStorySettings(body);
    }

    public CompletableFuture<JsonObject> saveDescription(final String name, final String description) {
        final JsonObject body = new JsonObject();
        body.addProperty("name", name);
        body.addProperty("description", description);
        final JsonObject configuration = new JsonObject();
        configuration.add("description", body);
        return request(REALMS, "POST", "worlds/" + this.realmId + "/configuration", configuration);
    }

    public CompletableFuture<JsonObject> saveWorldOptions(final String name, final String description,
                                                           final JsonObject options) {
        final JsonObject body = new JsonObject();
        final JsonObject text = new JsonObject();
        text.addProperty("name", name);
        text.addProperty("description", description);
        body.add("description", text);
        final JsonObject nativeOptions = new JsonObject();
        for (final String key :
                List.of(
                        "slotName",
                        "gameMode",
                        "difficulty",
                        "hardcore",
                        "cheatsAllowed",
                        "texturePacksRequired",
                        "worldSettings")) {
            if (options.has(key)) nativeOptions.add(key, options.get(key).deepCopy());
        }
        body.add("options", nativeOptions);
        final JsonArray settings = new JsonArray();
        final JsonObject forceMode = new JsonObject();
        forceMode.addProperty("name", "forceGameType");
        forceMode.addProperty("value", BedrockRealmData.bool(options, "forceGameMode"));
        settings.add(forceMode);
        final JsonObject hardcore = new JsonObject();
        hardcore.addProperty("name", "isHardcore");
        hardcore.addProperty("value", BedrockRealmData.bool(options, "hardcore"));
        settings.add(hardcore);
        body.add("settings", settings);
        return request(REALMS, "POST", "worlds/" + this.realmId + "/configuration", body);
    }

    public CompletableFuture<JsonObject> backups(final int slot) {
        return request(MODERN, "GET", this.backupPath(slot), null);
    }

    public CompletableFuture<JsonObject> restoreBackup(final int slot, final String backupId) {
        return request(
                MODERN, "PUT", this.backupPath(slot) + "/restore/" + identifier(backupId), null);
    }

    public CompletableFuture<JsonObject> saveBackup(
            final int slot, final String name, final Collection<String> replace) {
        return request(MODERN, "POST", this.backupPath(slot), backupBody(name, replace));
    }

    public CompletableFuture<JsonObject> saveAutomaticBackup(
            final int slot,
            final String backupId,
            final String name,
            final Collection<String> replace) {
        return request(
                MODERN,
                "POST",
                this.backupPath(slot) + "/" + identifier(backupId) + "/save",
                backupBody(name, replace));
    }

    public CompletableFuture<JsonObject> renameBackup(
            final int slot, final String backupId, final String name) {
        final JsonObject body = new JsonObject();
        body.addProperty("name", name);
        return request(MODERN, "PUT", this.backupPath(slot) + "/" + identifier(backupId), body);
    }

    public CompletableFuture<JsonObject> deleteBackup(final int slot, final String backupId) {
        return request(MODERN, "DELETE", this.backupPath(slot) + "/" + identifier(backupId), null);
    }

    public CompletableFuture<Long> currentWorldSize(final int slot) {
        return request(MODERN, "GET", this.backupPath(slot) + "/currentSize", null)
                .thenApply(
                        response -> {
                            final JsonObject result = BedrockRealmData.result(response);
                            if (!result.has("sizeInBytes"))
                                throw new IllegalStateException(
                                        "The Realm did not return its world size");
                            final long size = BedrockRealmData.number(result, "sizeInBytes");
                            if (size < 0)
                                throw new IllegalStateException(
                                        "The Realm returned an invalid world size");
                            return size;
                        });
    }

    public CompletableFuture<JsonObject> downloadBackup(final int slot, final String backupId) {
        return request(
                MODERN,
                "GET",
                this.backupPath(slot)
                        + "/download/"
                        + (backupId.isBlank() ? "latest" : identifier(backupId)),
                null);
    }

    private String backupPath(final int slot) {
        if (slot < 1 || slot > 3) throw new IllegalArgumentException("Invalid Realm slot");
        return "worlds/" + this.realmId + "/backups/" + slot;
    }

    private static JsonObject backupBody(final String name, final Collection<String> replace) {
        final JsonObject body = new JsonObject();
        body.addProperty("name", name);
        final JsonArray replacements = new JsonArray();
        replace.forEach(id -> replacements.add(identifier(id)));
        body.add("backupsToReplace", replacements);
        return body;
    }

    public CompletableFuture<JsonObject> roles() {
        return request(REALMS, "GET", "worlds/" + this.realmId + "/roles/", null);
    }

    public CompletableFuture<JsonObject> userRoles(final String xuid) {
        return request(REALMS, "GET", "roles/user/" + xuid(xuid), null);
    }

    public CompletableFuture<JsonObject> assignRole(
            final String xuid, final boolean administrator) {
        final JsonObject body = new JsonObject();
        body.addProperty("worldId", this.realmId);
        body.addProperty("userId", xuid(xuid));
        body.addProperty("roleName", administrator ? "Admin" : "Player");
        return request(REALMS, "POST", "worlds/" + this.realmId + "/roles/users/assign/", body);
    }

    public CompletableFuture<JsonObject> adminLog() {
        return request(MODERN, "GET", "worlds/" + this.realmId + "/adminLog/", null);
    }

    public CompletableFuture<JsonObject> inviteLinks() {
        return request(REALMS, "GET", "links/v1?worldId=" + this.realmId, null);
    }

    public CompletableFuture<JsonObject> createInviteLink(final long expirationDate) {
        final JsonObject body = new JsonObject();
        body.addProperty("worldId", this.realmId);
        body.addProperty("type", "INFINITE");
        if (expirationDate > 0) body.addProperty("expirationDate", expirationDate);
        body.addProperty("enabled", true);
        return request(REALMS, "POST", "links/v1", body);
    }

    public CompletableFuture<JsonObject> updateInviteLink(
            final String id, final boolean enabled, final long expirationDate) {
        final JsonObject body = new JsonObject();
        body.addProperty("linkId", identifier(id));
        body.addProperty("worldId", this.realmId);
        body.addProperty("enabled", enabled);
        if (expirationDate > 0) body.addProperty("expirationDate", expirationDate);
        return request(REALMS, "POST", "links/v1/update", body);
    }

    public CompletableFuture<JsonObject> deleteInviteLink(final String id) {
        return request(REALMS, "DELETE", "links/v1/delete/" + identifier(id), null);
    }

    public CompletableFuture<JsonObject> regions() {
        return request(REALMS, "GET", "regions/preferredRegions", null);
    }

    public CompletableFuture<JsonObject> serverSettings() {
        return request(REALMS, "GET", "worlds/" + this.realmId + "/configuration/tier", null);
    }

    public CompletableFuture<JsonObject> setServerLimit(final String setting, final int value) {
        if (!setting.matches("maxPlayers|renderDistance|simDistance"))
            throw new IllegalArgumentException("Invalid server setting");
        return request(
                REALMS,
                "PUT",
                "worlds/" + this.realmId + "/configuration/" + setting + "/" + value,
                null);
    }

    public CompletableFuture<JsonObject> packs() {
        return request(REALMS, "GET", "world/" + this.realmId + "/content", null);
    }

    public CompletableFuture<Boolean> subpacksEnabled() {
        return request(REALMS, "GET", "feature/v1", null)
                .thenApply(
                        response ->
                                BedrockRealmData.array(response, "result").asList().stream()
                                        .anyMatch(
                                                flag ->
                                                        flag.isJsonPrimitive()
                                                                && flag.getAsString()
                                                                        .equals(
                                                                                "enable_subpacks")));
    }

    public CompletableFuture<JsonObject> savePacks(
            final JsonArray resourcePacks, final JsonArray behaviorPacks) {
        final JsonObject body = new JsonObject();
        body.add("resourcePacks", packSettings(resourcePacks));
        body.add("behaviorPacks", packSettings(behaviorPacks));
        return this.subpacksEnabled()
                .thenCompose(
                        enabled -> {
                            if (enabled)
                                return request(
                                        REALMS, "POST", "world/" + this.realmId + "/content", body);
                            final JsonArray ids = new JsonArray();
                            for (final JsonArray packs : List.of(resourcePacks, behaviorPacks)) {
                                for (final var pack : packs) {
                                    if (pack.isJsonObject())
                                        ids.add(
                                                BedrockRealmData.text(
                                                        pack.getAsJsonObject(), "packId"));
                                }
                            }
                            return request(
                                    REALMS, "POST", "world/" + this.realmId + "/content", ids);
                        });
    }

    private static JsonArray packSettings(final JsonArray packs) {
        final JsonArray settings = new JsonArray();
        for (final JsonElement value : packs) {
            if (!value.isJsonObject()) continue;
            final JsonObject pack = value.getAsJsonObject();
            final JsonObject nativePack = new JsonObject();
            for (final String key :
                    List.of("packId", "version", "position", "subpackIndex", "isMarketplacePack")) {
                if (pack.has(key)) nativePack.add(key, pack.get(key).deepCopy());
            }
            settings.add(nativePack);
        }
        return settings;
    }

    public CompletableFuture<JsonObject> saveRegion(final JsonObject region) {
        final JsonObject body = new JsonObject();
        body.add("regionSelectionPreference", region.deepCopy());
        return request(REALMS, "POST", "worlds/" + this.realmId + "/configuration", body);
    }

    public CompletableFuture<JsonObject> blockedPlayers() {
        return request(REALMS, "GET", "worlds/" + this.realmId + "/blocklist", null);
    }

    public CompletableFuture<JsonObject> blockPlayer(final String userId, final boolean block) {
        return request(
                REALMS,
                block ? "POST" : "DELETE",
                "worlds/" + this.realmId + "/blocklist/" + xuid(userId),
                null);
    }

    public CompletableFuture<JsonObject> uploadPacks(final int slot) {
        if (slot < 1 || slot > 3) throw new IllegalArgumentException("Invalid Realm slot");
        return request(REALMS, "GET", "archive/upload/packs/" + this.realmId + "/" + slot, null);
    }

    public CompletableFuture<JsonObject> uploadWorld(final int slot) {
        if (slot < 1 || slot > 3) throw new IllegalArgumentException("Invalid Realm slot");
        return request(REALMS, "GET", "archive/upload/world/" + this.realmId + "/" + slot, null);
    }

    public CompletableFuture<JsonObject> downloadWorld(final int slot) {
        if (slot < 1 || slot > 3) throw new IllegalArgumentException("Invalid Realm slot");
        return request(REALMS, "GET", "archive/download/world/" + this.realmId + "/" + slot, null);
    }

    public CompletableFuture<JsonObject> resetWorld() {
        return request(REALMS, "PUT", "worlds/" + this.realmId + "/reset", null);
    }

    public CompletableFuture<JsonObject> subscription() {
        return request(REALMS, "GET", "subscriptions/" + this.realmId + "/details", null);
    }

    public CompletableFuture<JsonObject> changeDefaultPermission(final String permission) {
        if (!permission.matches("VISITOR|MEMBER|OPERATOR")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid default Realm permission"));
        }
        final JsonObject body = new JsonObject();
        body.addProperty("permission", permission);
        return request(REALMS, "PUT", "worlds/" + this.realmId + "/defaultPermission", body);
    }

    public CompletableFuture<JsonObject> changePermission(final String xuid, final String permission) {
        if (!xuid.matches("[0-9]+") || !permission.matches("VISITOR|MEMBER|OPERATOR")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Realm player or permission"));
        }
        final JsonObject body = new JsonObject();
        body.addProperty("xuid", xuid);
        body.addProperty("permission", permission);
        return request(REALMS, "PUT", "worlds/" + this.realmId + "/userPermission", body);
    }

    public CompletableFuture<JsonObject> updateInvite(final String xuid, final boolean add) {
        if (!xuid.matches("[0-9]+")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Realm player"));
        }
        final JsonObject invites = new JsonObject();
        invites.addProperty(xuid, add ? "ADD" : "REMOVE");
        final JsonObject body = new JsonObject();
        body.add("invites", invites);
        return request(REALMS, "PUT", "invites/" + this.realmId + "/invite/update", body);
    }

    public CompletableFuture<JsonObject> activateSlot(final int slot) {
        if (slot < 1 || slot > 3) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Realm slot"));
        }
        return request(REALMS, "PUT", "worlds/" + this.realmId + "/slot/" + slot, null);
    }

    public CompletableFuture<JsonObject> setOpen(final boolean open) {
        return request(REALMS, "PUT", "worlds/" + this.realmId + (open ? "/open" : "/close"), null);
    }

    private static String xuid(final String value) {
        if (!value.matches("[0-9]{1,20}"))
            throw new IllegalArgumentException("Invalid Xbox player");
        return value;
    }

    private static String identifier(final String value) {
        if (!value.matches("[A-Za-z0-9_-]{1,256}"))
            throw new IllegalArgumentException("Invalid Realm identifier");
        return value;
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private CompletableFuture<JsonObject> request(
            final BedrockRealmHttp.Endpoint endpoint,
            final String method,
            final String path,
            final JsonElement body) {
        return this.transport
                .send(new BedrockRealmHttp.Request(endpoint, method, path, body))
                .thenApply(
                        json -> {
                            if (json.isJsonObject()) return json.getAsJsonObject();
                            final JsonObject result = new JsonObject();
                            if (!json.isJsonNull()) result.add("result", json);
                            return result;
                        });
    }
}
