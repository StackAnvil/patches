/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
package net.pistonmaster.stackanvil.actors;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class EquipmentPlaybackTest {
    @Test
    void unchangedEquipmentKeepsItsPlaybackClockUntilRemoved() {
        var slots = new EquipmentPlayback<String, String, String>();
        var first = slots.update("hand", "wand", 2, () -> "model");
        assertSame(first, slots.update("hand", "wand", 8, () -> fail("Recreated")));
        assertEquals(1F, first.elapsed(22));
        slots.update("hand", null, 25, () -> null);
        assertNotSame(first, slots.update("hand", "wand", 30, () -> "model"));
    }
}
