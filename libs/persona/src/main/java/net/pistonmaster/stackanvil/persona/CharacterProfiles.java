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
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Account profile parsing and slot edits. The host submits the resulting requests. */
public final class CharacterProfiles {
    private CharacterProfiles() {}

    public record AccountWardrobe(List<Slot> slots, int activeSlot, int profileVersion, JsonObject settingsProfile) {}
    public record Slot(int number, String arm, String skinColor, List<String> pieceIds, String profileHash, JsonObject profile) {
        public boolean occupied() {
            return !pieceIds.isEmpty();
        }
    }

    public static AccountWardrobe parse(final JsonObject profiles) throws IOException {
        if (!profiles.has("result") || !profiles.get("result").isJsonArray()) {
            throw new IOException("Bedrock character profiles response has no slots");
        }
        final JsonArray result = array(profiles, "result");
        JsonObject settings = null;
        for (final JsonElement element : result) {
            if (element.isJsonObject() && "personaProfile".equals(string(element.getAsJsonObject(), "slotname"))) {
                settings = element.getAsJsonObject().deepCopy();
                break;
            }
        }
        if (settings == null) {
            throw new IOException("Bedrock account settings profile is missing");
        }
        final JsonArray settingsEntries = array(object(settings, "personaCollection"), "universalApp");
        final String activeName = settingsEntries.isEmpty() || !settingsEntries.get(0).isJsonObject() ? ""
            : string(settingsEntries.get(0).getAsJsonObject(), "lastUsedPersonaSlot");
        int activeSlot = 0;
        for (int index = 1; index <= 5; index++) {
            if (("persona_profile_persona" + index).equals(activeName)) {
                activeSlot = index;
                break;
            }
        }
        final List<Slot> slots = new ArrayList<>(5);
        for (int index = 0; index < 5; index++) {
            final String expectedName = "personaProfile" + (index + 1);
            JsonObject slot = null;
            for (final JsonElement element : result) {
                if (element.isJsonObject() && expectedName.equals(string(element.getAsJsonObject(), "slotname"))) {
                    slot = element.getAsJsonObject();
                    break;
                }
            }
            if (slot == null) {
                // A new account has never saved a character, so the service returns only its settings profile.
                slot = emptySlot(expectedName);
            }
            final JsonObject collection = object(slot, "personaCollection");
            final JsonArray pieces = array(collection, "universalApp");
            String arm = "";
            String skinColor = "";
            final List<String> pieceIds = new ArrayList<>();
            for (final JsonElement element : pieces) {
                if (!element.isJsonObject()) {
                    continue;
                }
                final JsonObject piece = element.getAsJsonObject();
                if (piece.has("skin")) {
                    arm = string(piece, "arm");
                    skinColor = string(piece, "skcol");
                } else if (piece.has("id")) {
                    pieceIds.add(string(piece, "id"));
                }
            }
            slots.add(new Slot(index + 1, arm, skinColor, List.copyOf(pieceIds), string(slot, "profileHash"), slot.deepCopy()));
        }
        return new AccountWardrobe(List.copyOf(slots), activeSlot,
            profiles.has("profileVersion") ? profiles.get("profileVersion").getAsInt() : 0, settings);
    }

    public static JsonObject selectionRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size()) {
            throw new IOException("Character slot is out of range");
        }
        final Slot slot = wardrobe.slots().get(slotNumber - 1);
        if (!slot.occupied()) {
            throw new IOException("Character slot has no saved recipe");
        }
        final JsonObject settings = settingsForSlot(wardrobe, slotNumber);
        final JsonArray objects = new JsonArray();
        objects.add(appearanceObject("personaProfile", settings));
        objects.add(appearanceObject("personaProfile" + slotNumber, slot.profile()));
        final JsonObject request = new JsonObject();
        request.add("appearanceObjects", objects);
        return request;
    }

    public static JsonObject copyActiveRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        requireEmptySlot(wardrobe, slotNumber);
        if (wardrobe.activeSlot() < 1 || wardrobe.activeSlot() > wardrobe.slots().size()
            || !wardrobe.slots().get(wardrobe.activeSlot() - 1).occupied()) {
            throw new IOException("Select a saved character to copy first");
        }
        return editRequest(slotNumber, settingsForSlot(wardrobe, slotNumber),
            wardrobe.slots().get(wardrobe.activeSlot() - 1).profile());
    }

    public static void requireEmptySlot(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size()
            || wardrobe.slots().get(slotNumber - 1).occupied()) {
            throw new IOException("Choose an empty character slot");
        }
    }

    public static JsonObject deleteRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size()
            || !wardrobe.slots().get(slotNumber - 1).occupied()) {
            throw new IOException("Choose a saved character to delete");
        }
        final JsonObject edited = wardrobe.slots().get(slotNumber - 1).profile().deepCopy();
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        if (entries.isEmpty() || !entries.get(0).isJsonObject() || !entries.get(0).getAsJsonObject().has("skin")) {
            throw new IOException("This character has no base appearance");
        }
        final JsonObject base = entries.get(0).getAsJsonObject().deepCopy();
        while (!entries.isEmpty()) {
            entries.remove(0);
        }
        entries.add(base);
        int activeSlot = wardrobe.activeSlot();
        if (activeSlot == slotNumber) {
            activeSlot = wardrobe.slots().stream().filter(slot -> slot.number() != slotNumber && slot.occupied())
                .mapToInt(Slot::number).findFirst().orElseThrow(() -> new IOException("Keep one saved character before deleting this one"));
        }
        final JsonObject settings = activeSlot == wardrobe.activeSlot()
            ? wardrobe.settingsProfile() : settingsForSlot(wardrobe, activeSlot);
        final JsonObject request = editRequest(slotNumber, settings, edited);
        request.getAsJsonArray("appearanceObjects").get(0).getAsJsonObject()
            .getAsJsonObject("personaAppearance").addProperty("offlineUpdate", true);
        return request;
    }

    public static JsonObject settingsForSlot(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        final JsonObject settings = wardrobe.settingsProfile().deepCopy();
        final JsonArray settingsEntries = array(object(settings, "personaCollection"), "universalApp");
        if (settingsEntries.isEmpty() || !settingsEntries.get(0).isJsonObject()) {
            throw new IOException("Bedrock account settings have no active slot");
        }
        settingsEntries.get(0).getAsJsonObject().addProperty("lastUsedPersonaSlot", "persona_profile_persona" + slotNumber);
        return settings;
    }

    public static JsonObject appearanceObject(final String name, final JsonObject profile) throws IOException {
        if (!profile.has("version") || !profile.has("personaCollection")) {
            throw new IOException("Bedrock character profile is incomplete");
        }
        final JsonObject appearance = new JsonObject();
        appearance.add("version", profile.get("version").deepCopy());
        appearance.add("personaCollection", profile.get("personaCollection").deepCopy());
        final JsonObject object = new JsonObject();
        object.addProperty("profileName", name);
        object.add("personaAppearance", appearance);
        return object;
    }

    private static JsonObject emptySlot(final String name) {
        final JsonObject collection = new JsonObject();
        collection.add("universalApp", new JsonArray());
        final JsonObject slot = new JsonObject();
        slot.addProperty("slotname", name);
        slot.addProperty("version", "0.0.0");
        slot.add("personaCollection", collection);
        return slot;
    }

    private static JsonObject object(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static JsonArray array(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonArray() ? parent.getAsJsonArray(key) : new JsonArray();
    }

    private static String string(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonPrimitive() ? parent.get(key).getAsString() : "";
    }

    public static JsonObject editRequest(final int slotNumber, final JsonObject settings,
                                          final JsonObject edited) throws IOException {
        final JsonArray objects = new JsonArray();
        objects.add(appearanceObject("personaProfile", settings));
        objects.add(appearanceObject("personaProfile" + slotNumber, edited));
        final JsonObject request = new JsonObject();
        request.add("appearanceObjects", objects);
        return request;
    }

    public static JsonObject armSizeChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                           final String armSize) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size()
            || !("wide".equals(armSize) || "slim".equals(armSize))) {
            throw new IOException("Invalid arm size");
        }
        final Slot target = wardrobe.slots().get(slotNumber - 1);
        if (!target.occupied() || !("wide".equals(target.arm()) || "slim".equals(target.arm()))) {
            throw new IOException("This character has no editable arm size");
        }
        if (armSize.equals(target.arm())) {
            throw new IOException("This arm size is already equipped");
        }
        final JsonObject edited = target.profile().deepCopy();
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        if (entries.isEmpty() || !entries.get(0).isJsonObject() || !entries.get(0).getAsJsonObject().has("skin")) {
            throw new IOException("This character has no base entry");
        }
        entries.get(0).getAsJsonObject().addProperty("arm", armSize);
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    public static JsonObject personaEditRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                                 final JsonObject edited) throws IOException {
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        if (entries.isEmpty() || !entries.get(0).isJsonObject()) throw new IOException("This character has no base entry");
        entries.get(0).getAsJsonObject().addProperty("skin", false);
        return editRequest(slotNumber, wardrobe.settingsProfile(), edited);
    }
}
