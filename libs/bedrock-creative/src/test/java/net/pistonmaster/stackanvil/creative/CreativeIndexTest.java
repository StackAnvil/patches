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
package net.pistonmaster.stackanvil.creative;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CreativeIndexTest {
    @Test
    void retainsUnnamedGroupsAndSearchesByFinalCategory() {
        record Group(int category, String label) {}
        final var tools = new Group(2, "tools");
        final var blank = new Group(2, "");
        assertEquals(List.of(tools, blank, blank), CreativeIndex.register(
                List.of(new Group(0, "hidden"), tools, tools, blank, blank), Group::category, Group::label));
        final var index = CreativeIndex.build(List.of(List.of("a"), List.of("b")), i -> 2,
                List.of("b", "a"), entry -> entry.equals("a") ? 5 : 2);
        assertEquals(List.of("a", "b"), index.categories().get(2));
        assertEquals(List.of("b"), index.search());
    }
}
