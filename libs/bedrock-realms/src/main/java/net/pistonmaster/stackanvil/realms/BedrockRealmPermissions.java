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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Set;

/** Native actions are hierarchical: world:view does not grant world:restore. */
public record BedrockRealmPermissions(boolean owner, Set<String> actions) {
    public BedrockRealmPermissions {
        actions = Set.copyOf(actions);
    }

    public boolean allows(final String action) {
        if (this.owner) return true;
        return this.actions.stream()
                .anyMatch(granted -> action.equals(granted) || action.startsWith(granted + ":"));
    }

    public static BedrockRealmPermissions resolve(
            final long realmId,
            final String userId,
            final JsonObject world,
            final JsonArray definitions,
            final JsonArray assignments) {
        final boolean owner = !userId.isBlank() && userId.equals(text(world, "ownerUUID"));
        final Set<String> roles = new HashSet<>();
        final Set<String> actions = new HashSet<>();
        for (final JsonElement element : array(world, "players")) {
            if (!element.isJsonObject()) continue;
            final JsonObject player = element.getAsJsonObject();
            if (userId.equals(text(player, "uuid")) && !text(player, "role").isBlank()) {
                roles.add(text(player, "role"));
            }
        }
        for (final JsonElement element : assignments) {
            if (!element.isJsonObject()) continue;
            final JsonObject assignment = element.getAsJsonObject();
            if (!Long.toString(realmId).equals(text(assignment, "realmId"))) continue;
            roles.add(text(assignment, "role"));
            for (final JsonElement action : array(assignment, "actions")) {
                if (action.isJsonPrimitive()) actions.add(action.getAsString());
            }
        }
        if (roles.isEmpty()) roles.add("Player");
        for (final JsonElement element : definitions) {
            if (!element.isJsonObject()) continue;
            final JsonObject definition = element.getAsJsonObject();
            if (roles.stream()
                    .noneMatch(role -> role.equalsIgnoreCase(text(definition, "roleName"))))
                continue;
            for (final JsonElement action : array(definition, "actions")) {
                if (action.isJsonPrimitive()) actions.add(action.getAsString());
            }
        }
        return new BedrockRealmPermissions(owner, actions);
    }

    private static String text(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static JsonArray array(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }
}
