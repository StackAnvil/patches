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
package net.pistonmaster.stackanvil.movement;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MovementCorrectionTimingTest {

    @Test
    void queuesTheFollowingSnapshotAndRejectsExpiredUnsignedClocks() {
        assertNull(new MovementCorrectionTiming(0, 105, 25, 100, -1).locate(20, 25));
        assertNull(new MovementCorrectionTiming(99, 105, 25, 100, -1).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(21, true, false), new MovementCorrectionTiming(100, 105, 25, 100, -1).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(25, true, false), new MovementCorrectionTiming(104, 105, 25, 100, -1).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(26, true, true), new MovementCorrectionTiming(105, 105, 25, 100, -1).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(25, false, false), new MovementCorrectionTiming(-1, 105, 25, 100, -1).locate(20, 25));
    }

    @Test
    void projectsTheClockAtReceiptAndIntersectsBothHistoryWindows() {
        assertEquals(new MovementCorrectionTiming.Placement(26, true, false), new MovementCorrectionTiming(105, 105, 25, 100, -1).locate(20, 28));
        assertEquals(new MovementCorrectionTiming.Placement(29, true, true), new MovementCorrectionTiming(108, 105, 25, 100, -1).locate(20, 28));
        assertNull(new MovementCorrectionTiming(102, 105, 25, 100, -1).locate(24, 28));
        assertNull(new MovementCorrectionTiming(100, 105, 25, 100, -1).locate(26, 25));
        assertNull(new MovementCorrectionTiming(100, 105, 25, 100, -1).locate(20, 24));
    }

    @Test
    void preservesNativeWrapOrderingAndCapsBeforeIncrementing() {
        assertEquals(new MovementCorrectionTiming.Placement(24, false, false), new MovementCorrectionTiming(-1, 1, 25, -4, -1).locate(20, 25));
        assertNull(new MovementCorrectionTiming(1, 1, 25, -4, -1).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(25, false, false), new MovementCorrectionTiming(-1, 5, 25, 0, 20).locate(20, 25));
        assertEquals(new MovementCorrectionTiming.Placement(23, true, false), new MovementCorrectionTiming(100, 105, 25, 100, 23).locate(20, 25));
    }

}
