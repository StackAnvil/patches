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
package net.pistonmaster.stackanvil.jsonui;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class CollectionWindowTest {
    @Test
    void combinesRetainedAndVisibleItemsWithoutDuplicates() {
        assertEquals(List.of(1, 2, 3, 4), new CollectionWindow(2, 4, 1, 2).indices(5));
        assertEquals(List.of(2), new CollectionWindow(7, 3).indices(3));
        assertTrue(new CollectionWindow(0, 2).indices(0).isEmpty());
    }
}
