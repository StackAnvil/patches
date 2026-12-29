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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class EmoteWheelTest {
    @Test
    void sendsDistinctAvailableSlotsAndResetsOnReconnect() {
        final var id = UUID.randomUUID();
        final var wheel = new EmoteWheel(List.of(id.toString(), id + "/extra", "invalid"));
        final var sent = new ArrayList<List<UUID>>();
        wheel.advertise(i -> true, sent::add);
        wheel.advertise(i -> true, sent::add);
        assertTrue(wheel.tryPlay(0, 1, 10));
        assertFalse(wheel.tryPlay(1, 2, 10));
        wheel.resetConnection();
        wheel.advertise(i -> true, sent::add);
        assertEquals(List.of(List.of(id), List.of(id)), sent);
    }
}
