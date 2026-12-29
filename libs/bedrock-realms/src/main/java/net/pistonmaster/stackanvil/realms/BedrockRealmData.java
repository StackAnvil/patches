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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Decodes the modern saves response used by Bedrock 1.26.51. */
public final class BedrockRealmData {
    private BedrockRealmData() {}

    public static String text(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    public static boolean bool(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }

    public static long number(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsLong() : 0;
    }

    public static JsonObject object(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    public static JsonArray array(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    public static JsonObject result(final JsonObject response) {
        return response.has("result") && response.get("result").isJsonObject()
                ? response.getAsJsonObject("result")
                : response;
    }

    public static Saves saves(final JsonObject response) {
        final JsonObject result = result(response);
        final JsonObject saved = object(result, "savedBackups");
        final List<Backup> backups = new ArrayList<>();
        append(backups, array(saved, "backups"), false);
        append(backups, array(result, "automaticBackups"), true);
        return new Saves(
                List.copyOf(backups), number(saved, "storageUsed"), number(saved, "storageTotal"));
    }

    private static void append(
            final List<Backup> backups, final JsonArray source, final boolean automatic) {
        source.asList().stream()
                .filter(JsonElement::isJsonObject)
                .map(JsonElement::getAsJsonObject)
                .filter(backup -> !text(backup, "backupId").isBlank())
                .sorted(
                        Comparator.comparing((JsonObject backup) -> text(backup, "date"))
                                .reversed())
                .forEach(
                        backup ->
                                backups.add(
                                        new Backup(
                                                text(backup, "backupId"),
                                                text(backup, "backupName"),
                                                text(backup, "date"),
                                                number(backup, "uncompressedSize"),
                                                number(backup, "compressedSize"),
                                                automatic)));
    }

    public record Backup(
            String id,
            String name,
            String date,
            long size,
            long compressedSize,
            boolean automatic) {}

    public record Saves(List<Backup> backups, long used, long total) {
        public boolean fits(final long size) {
            return this.fits(size, Set.of());
        }

        public boolean fits(final long size, final Set<String> replacements) {
            if (size < 0 || this.used < 0 || this.total < 0) return false;
            long retained = this.used;
            for (final Backup backup : this.backups) {
                if (!backup.automatic()
                        && replacements.contains(backup.id())
                        && backup.size() > 0) {
                    retained -= Math.min(retained, backup.size());
                }
            }
            return retained <= this.total && size <= this.total - retained;
        }
    }

    public static String size(final long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }
}
