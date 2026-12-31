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
package net.pistonmaster.stackanvil.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class StyledTextTest {
    @Test
    void slicingRetainsColorUntilReset() {
        var run = StyledText.format("§cABC§rD").sub(1, 4);
        assertEquals("BCD", run.text());
        assertNotEquals(0, run.colors()[0]);
        assertEquals(run.colors()[0], run.colors()[1]);
        assertEquals(0, run.colors()[2]);
    }

    @Test
    void wrapKeepsWideCharactersAndTheirColorsTogetherEvenOnNarrowLines() {
        var lines = StyledText.wrap(String::length, StyledText.format("§cA\uD83D\uDE42§rB"), 1);
        assertEquals(3, lines.size());
        assertEquals("A", lines.get(0).text());
        assertEquals("\uD83D\uDE42", lines.get(1).text());
        int red = lines.get(0).colors()[0];
        assertArrayEquals(new int[]{red, red}, lines.get(1).colors());
        assertEquals("B", lines.get(2).text());
        assertEquals(0, lines.get(2).colors()[0]);
    }

    @Test
    void ellipsisReplacesTheEntireCharacterWhenOnlyHalfWouldFit() {
        String label = "A\uD83D\uDE42BC";
        assertEquals("A…", StyledText.ellipsize(String::length, label, 3));
        assertEquals("A\uD83D\uDE42…", StyledText.ellipsize(String::length, label, 4));
    }
}
