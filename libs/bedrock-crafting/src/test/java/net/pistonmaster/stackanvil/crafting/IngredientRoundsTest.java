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

class IngredientRoundsTest {

    @Test
    void aSharedStackIsSpentOnlyOnceAcrossMatchingIngredients() {
        var result = IngredientRounds.count(2, index -> false, List.of(
                new IngredientRounds.Supply<>(5, List.of(0, 1), List.of("oak"))));
        assertEquals(2, result.count());
        assertEquals(3, result.rounds().getFirst().getFirst().amount());
        assertEquals(2, result.rounds().getFirst().getLast().amount());
    }
}
