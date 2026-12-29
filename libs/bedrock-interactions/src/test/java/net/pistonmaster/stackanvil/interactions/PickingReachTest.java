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

final class PickingReachTest {
    @Test
    void actorEdgeIsInclusiveButBlockCenterIsExclusive() {
        assertTrue(PickingReach.actor(0, 0, 0, 4, 2, -1, -1, 3, 1, 1));
        assertFalse(PickingReach.block(.5, .5, .5, 2, 2, 0, 0));
    }
}
