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
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Emotes form a contiguous run before any trailing classic skin entries. */
public final class ProfileEmotes {
    private ProfileEmotes() {}

    private static final Pattern CLASSIC_ID = Pattern.compile("([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})\\.([0-9]+)");

    public static int emoteStart(final JsonArray entries, final Predicate<String> matches) {
        final int end = emoteEnd(entries);
        int start = end;
        while (start > 0 && entries.get(start - 1).isJsonObject()) {
            final String id = string(entries.get(start - 1).getAsJsonObject(), "id");
            if (!id.endsWith("/e") && !id.endsWith("/de")
                && !matches.test(id)) {
                break;
            }
            start--;
        }
        return start == end ? -1 : start;
    }

    public static int emoteEnd(final JsonArray entries) {
        int end = entries.size();
        while (end > 0 && entries.get(end - 1).isJsonObject()
            && CLASSIC_ID.matcher(string(entries.get(end - 1).getAsJsonObject(), "id")).matches()) end--;
        return end;
    }

    private static String string(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonPrimitive() ? parent.get(key).getAsString() : "";
    }
}
