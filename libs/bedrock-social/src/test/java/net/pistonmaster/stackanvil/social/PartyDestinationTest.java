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

package net.pistonmaster.stackanvil.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PartyDestinationTest {
    @Test
    void distinguishesDifferentExternalPorts() {
        var first = new BedrockPartyDestination(BedrockPartyDestination.Type.External, "example.org", 19132,
                "Lobby", "", BedrockPartyDestination.Intent.Notify);
        var other = new BedrockPartyDestination(BedrockPartyDestination.Type.External, "example.org", 19133,
                "Lobby", "", BedrockPartyDestination.Intent.Notify);
        assertFalse(first.sameTarget(other));
    }
}
