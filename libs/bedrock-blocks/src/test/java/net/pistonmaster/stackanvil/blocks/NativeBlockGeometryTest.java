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
package net.pistonmaster.stackanvil.blocks;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class NativeBlockGeometryTest {

    @Test
    void envelopesPlanesBeforeWorldFloatRoundingAndRetainsTheCollapsedPrimary() {
        final var geometry = new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(0, 0, 0, 0, 1, 1),
                new CustomBlockVisual.Box(1, 0, 0, 1, 1, 1)), CustomBlockOffset.NONE);
        assertEquals(new CustomBlockVisual.Box(0, 64, 0, 1, 65, 1), geometry.primaryBoundsAt(0, 64, 0));
        assertEquals(new CustomBlockVisual.Box(16777216, 64, 16777216, 16777216, 65, 16777216),
                geometry.primaryBoundsAt(16777216, 64, 16777216));
        assertTrue(geometry.cameraBoxesAt(16777216, 64, 16777216).isEmpty());
    }

    @Test
    void disabledCollisionDoesNotTranslateTheZeroBoundsOrApplyOffsets() {
        final var offset = new CustomBlockOffset(new CustomBlockOffset.Axis(1, 1, 0), CustomBlockOffset.ZERO, CustomBlockOffset.ZERO);
        assertEquals(new CustomBlockVisual.Box(0, 0, 0, 0, 0, 0),
                new NativeBlockGeometry(List.of(), offset).primaryBoundsAt(-17, -64, 93));
    }

}
