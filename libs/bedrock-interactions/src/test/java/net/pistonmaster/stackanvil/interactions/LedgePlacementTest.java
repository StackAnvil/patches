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
package net.pistonmaster.stackanvil.interactions;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class LedgePlacementTest {
    @Test
    void cornerTiePrefersEastAtPitchCutoff() {
        var eye = new LedgePlacement.Point(.5, 2, .5);
        var end = new LedgePlacement.Point(2, 0, 2);
        assertNull(LedgePlacement.project(0, 0, 0, eye, end, 44));
        var hit = LedgePlacement.project(0, 0, 0, eye, end, 45);
        assertEquals(LedgePlacement.Face.EAST, hit.face());
        assertEquals(new LedgePlacement.Point(1, 1, 1), hit.cursor());
    }
}
