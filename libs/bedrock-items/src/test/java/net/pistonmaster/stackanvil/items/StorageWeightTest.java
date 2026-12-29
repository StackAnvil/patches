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
package net.pistonmaster.stackanvil.items;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class StorageWeightTest {
    @Test
    void rejectsRecursiveBundlesAndCountsNestedStorageOnce() {
        var source = new StorageWeight.Source<Integer>() {
            public StorageWeight.Properties properties(Integer item) {
                return item == 0 ? null : new StorageWeight.Properties(4, 64);
            }
            public int cachedWeight(Integer item) { return 0; }
            public Integer identity(Integer item) { return item; }
            public Integer[] contents(int id) { return new Integer[]{id == 1 ? 2 : id == 2 ? 0 : id}; }
            public boolean empty(Integer item) { return false; }
            public int amount(Integer item) { return 3; }
            public int maximum(Integer item) { return 16; }
        };
        assertNull(StorageWeight.resolve(3, source));
        assertEquals(16, StorageWeight.resolve(1, source).weight());
    }
}
