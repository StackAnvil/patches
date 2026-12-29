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
package net.pistonmaster.stackanvil.shapes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShapeLinesTest {
    @Test
    void usesLocalCoordinatesForWorldEndpoints() {
        final var line = new DebugShape(1, DebugShape.Kind.Line, new DebugShape.Point(4, 2, 1),
                null, null, null, null, null, null, null, new DebugShape.Line(new DebugShape.Point(6, 2, 0)));
        assertArrayEquals(new float[]{0, 0, 0, 2, 0, -1}, ShapeLines.lines(line));
        assertEquals(500000010L, DebugShape.expiry(.5F, 10));
    }
}
