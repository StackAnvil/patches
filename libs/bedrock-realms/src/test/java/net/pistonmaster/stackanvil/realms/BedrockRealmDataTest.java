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

import java.util.List;
import java.util.Set;

final class BedrockRealmDataTest {
    @Test
    void decodesManualAndAutomaticSavesWithoutLosingCompressedSize() {
        final JsonObject saved = new JsonObject();
        saved.addProperty("storageUsed", 12);
        saved.addProperty("storageTotal", 40);
        final JsonArray manual = new JsonArray();
        manual.add(backup("older", "2026-01-01T00:00:00Z", 10, 3));
        manual.add(backup("newer", "2026-01-02T00:00:00Z", 20, 9));
        manual.add(new JsonObject());
        saved.add("backups", manual);
        final JsonObject result = new JsonObject();
        result.add("savedBackups", saved);
        final JsonArray automatic = new JsonArray();
        automatic.add(backup("automatic", "2026-01-03T00:00:00Z", 30, 11));
        result.add("automaticBackups", automatic);
        final JsonObject response = new JsonObject();
        response.add("result", result);
        final var saves = BedrockRealmData.saves(response);
        assertEquals(
                List.of("newer", "older", "automatic"),
                saves.backups().stream().map(BedrockRealmData.Backup::id).toList());
        assertEquals(9, saves.backups().getFirst().compressedSize());
        assertFalse(saves.backups().getFirst().automatic());
        assertTrue(saves.backups().getLast().automatic());
        assertEquals(12, saves.used());
        assertTrue(saves.fits(28));
        assertFalse(saves.fits(29));
    }

    @Test
    void quotaChecksDoNotOverflowOrAcceptInvalidSizes() {
        final var saves = new BedrockRealmData.Saves(List.of(), Long.MAX_VALUE - 2, Long.MAX_VALUE);
        assertTrue(saves.fits(2));
        assertFalse(saves.fits(3));
        assertFalse(saves.fits(-1));
        assertFalse(new BedrockRealmData.Saves(List.of(), 10, 9).fits(0));
    }

    @Test
    void onlySelectedManualSavesFreeStorage() {
        final var saves =
                new BedrockRealmData.Saves(
                        List.of(
                                new BedrockRealmData.Backup("manual", "", "", 8, 3, false),
                                new BedrockRealmData.Backup("automatic", "", "", 30, 11, true)),
                        18,
                        20);
        assertFalse(saves.fits(8));
        assertTrue(saves.fits(8, Set.of("manual")));
        assertFalse(saves.fits(8, Set.of("automatic", "missing")));
        assertFalse(saves.fits(11, Set.of("manual")));
        assertFalse(saves.fits(Long.MAX_VALUE, Set.of("manual")));
    }

    private static JsonObject backup(String id, String date, long size, long compressed) {
        final JsonObject backup = new JsonObject();
        backup.addProperty("backupId", id);
        backup.addProperty("date", date);
        backup.addProperty("uncompressedSize", size);
        backup.addProperty("compressedSize", compressed);
        return backup;
    }
}
