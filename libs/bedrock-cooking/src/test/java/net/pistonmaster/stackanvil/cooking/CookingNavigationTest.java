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
package net.pistonmaster.stackanvil.cooking;

import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.*;

class CookingNavigationTest {
    @Test
    void completesPartialBatchesWithoutDiscardingExistingInput() {
        assertEquals(6, FurnacePlacement.target(3, 4, 12, 10, false));
        assertEquals(9, FurnacePlacement.target(3, 4, 12, 10, true));
        assertEquals(0, FurnacePlacement.target(3, 4, 5, 10, false));
    }

    @Test
    void skipsEmptyTabsAndWaitsForTheRecipeModel() {
        assertEquals(3, CookingNavigation.tab(false, 1, 0, 1, 1, 1));
        final var text = new CookingSearchText();
        text.edit("s");
        assertFalse(text.tick(false));
        text.edit("sand");
        assertTrue(text.tick(true));
        assertEquals("sand", text.value());
        assertFalse(text.tick(true));
    }
}
