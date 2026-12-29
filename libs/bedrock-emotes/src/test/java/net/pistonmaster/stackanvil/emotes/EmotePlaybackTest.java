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

package net.pistonmaster.stackanvil.emotes;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EmotePlaybackTest {
    @Test
    void lateAssetsUseReceiptTimeAndOnlyWorldSamplingSetsTheOrigin() {
        final var playback = new EmotePlayback<String, Double>(String::isEmpty, (a, b) -> (a - b) * (a - b));
        final var player = UUID.randomUUID();
        final var id = UUID.randomUUID();
        playback.start(player, id, "wave", 0, 20, 1_000_000_000L);
        assertNull(playback.current(player, 1_000_000_000L));
        playback.start(player, id, "wave", 0, 20, 500_000_000L);
        assertNull(playback.current(player, 500_000_000L).origin());
        assertEquals(0.5F, playback.sample(player, 10.0, 500_000_000L).seconds(500_000_000L));
        assertNotNull(playback.sample(player, 10.01, 550_000_000L));
        assertNull(playback.sample(player, 10.03, 600_000_000L));
        assertNull(playback.current(player, 600_000_000L));
    }
}
