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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

import java.util.Set;

final class BedrockRealmPermissionsTest {
    @Test
    void parentActionsGrantDescendantsButLeavesDoNotGrantSiblings() {
        final var broad = new BedrockRealmPermissions(false, Set.of("world"));
        final var narrow = new BedrockRealmPermissions(false, Set.of("world:view"));
        assertTrue(broad.allows("world:restore"));
        assertTrue(narrow.allows("world:view:details"));
        assertFalse(narrow.allows("world"));
        assertFalse(narrow.allows("world:restore"));
        assertFalse(broad.allows("worlds:restore"));
    }

    @Test
    void assignmentsRemainScopedToTheRequestedRealm() {
        final JsonObject world = new JsonObject();
        world.addProperty("ownerUUID", "10");
        final JsonObject assignment = new JsonObject();
        assignment.addProperty("realmId", 2);
        assignment.addProperty("role", "Admin");
        final JsonArray assignments = new JsonArray();
        assignments.add(assignment);
        final JsonObject role = new JsonObject();
        role.addProperty("roleName", "Admin");
        final JsonArray actions = new JsonArray();
        actions.add("world");
        role.add("actions", actions);
        final JsonArray roles = new JsonArray();
        roles.add(role);
        assertFalse(
                BedrockRealmPermissions.resolve(1, "20", world, roles, assignments)
                        .allows("world:restore"));
        assertTrue(
                BedrockRealmPermissions.resolve(2, "20", world, roles, assignments)
                        .allows("world:restore"));
        assertTrue(
                BedrockRealmPermissions.resolve(1, "10", world, roles, assignments)
                        .allows("world:restore"));
    }
}
