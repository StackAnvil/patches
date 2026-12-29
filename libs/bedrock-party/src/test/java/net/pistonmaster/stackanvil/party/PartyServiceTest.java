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

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import static org.junit.jupiter.api.Assertions.*;

class PartyServiceTest {

    @Test
    void skipsMissingMemberIdsAndUsesTheDefaultLobbyLimit() {
        var data = JsonParser.parseString("""
                {"id":"p","leader":{"xuid":"7"},"privacy":"open","members":[{},{"xuid":"7"}]}
                """).getAsJsonObject();
        var party = PartyService.parseParty(data);
        assertTrue(party.open());
        assertEquals(15, party.maxPlayers());
        assertEquals(1, party.members().size());
        assertEquals(party.leaderXuid(), party.members().getFirst().xuid());
    }
}
