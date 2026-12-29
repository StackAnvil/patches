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
package net.pistonmaster.stackanvil.crafting;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class IngredientAllocationTest {
    @Test
    void repeatedSourceCannotSupplyTheSameItemsTwice() {
        var sources = List.of("a", "a", "b");
        assertNull(IngredientAllocation.plan(5, sources, slot -> 2, (slot, count) -> true));
        var plan = IngredientAllocation.plan(3, sources, slot -> 2, (slot, count) -> true);
        assertEquals(List.of(new IngredientAllocation.Take<>("a", 2), new IngredientAllocation.Take<>("b", 1)), plan);
    }
}
