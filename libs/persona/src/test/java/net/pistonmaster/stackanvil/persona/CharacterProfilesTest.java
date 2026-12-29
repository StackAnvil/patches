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

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class CharacterProfilesTest {

    @Test
    void copyingAProfileChangesTheRequestWithoutChangingTheSelectedSlot() throws IOException {
        var data = JsonParser.parseString("""
                {"result":[{"slotname":"personaProfile","version":"1",
                "personaCollection":{"universalApp":[{"lastUsedPersonaSlot":"persona_profile_persona1"}]}},
                {"slotname":"personaProfile1","version":"1",
                "personaCollection":{"universalApp":[{"id":"shirt"}]}}]}
                """).getAsJsonObject();
        var wardrobe = CharacterProfiles.parse(data);
        var request = CharacterProfiles.copyActiveRequest(wardrobe, 2);
        assertEquals("personaProfile2", request.getAsJsonArray("appearanceObjects")
                .get(1).getAsJsonObject().get("profileName").getAsString());
        assertFalse(wardrobe.slots().get(1).occupied());
        assertThrows(IOException.class, () -> CharacterProfiles.deleteRequest(wardrobe, 1));
    }
}
