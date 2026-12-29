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

package net.pistonmaster.stackanvil.persona;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Appearance inputs from one equipped character, independent of account and inventory state. */
public interface PersonaStyle {
    String arm();

    String bodySize();

    String skinColor();

    JsonArray recipes();

    default boolean matches(final JsonObject source) {
        return matches(source, "arm_size", arm()) && matches(source, "body_size", bodySize());
    }

    default List<JsonObject> recipes(final PersonaPack pack) {
        final List<JsonObject> result = new ArrayList<>();
        for (final var entry : recipes()) {
            final JsonObject recipe = entry.getAsJsonObject();
            if (recipe.has("id")
                    && recipe.get("id").getAsString().split("/", 2)[0].equalsIgnoreCase(pack.id()))
                result.add(recipe);
        }
        return List.copyOf(result);
    }

    static int sideMask(final String id) {
        final int separator = id.indexOf('/');
        if (separator < 0) return 3;
        return switch (id.substring(separator + 1)) {
            case "l", "fl", "dl" -> 1;
            case "r", "fr", "dr" -> 2;
            default -> 3;
        };
    }

    private static boolean matches(
            final JsonObject source, final String property, final String expected) {
        return !source.has(property)
                || source.get(property).isJsonNull()
                || source.get(property).getAsString().isEmpty()
                || expected.equals(source.get(property).getAsString());
    }
}
