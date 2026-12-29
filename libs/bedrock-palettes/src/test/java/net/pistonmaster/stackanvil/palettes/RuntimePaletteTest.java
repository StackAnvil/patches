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
package net.pistonmaster.stackanvil.palettes;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class RuntimePaletteTest {
    @Test
    void preservesIdentityWhenEqualStatesShareTheSameHash() {
        String first = new String("a");
        String second = new String("a");
        var palette = new RuntimePalette<>(List.of(first, second), state -> 8);
        assertSame(second, palette.state(9));
        assertEquals(8, palette.registeredIdentifier(first));
        assertEquals(9, palette.identifier(first));
        var words = PackedIndices.pack(11, 3, index -> index == 9 ? 7 : index == 10 ? 5 : 0);
        assertArrayEquals(new int[]{7 << 27, 5}, words);
        assertEquals(5, PackedIndices.get(words, 3, 10));
        assertThrows(IllegalArgumentException.class, () -> PackedIndices.pack(1, 3, i -> 8));
    }
}
