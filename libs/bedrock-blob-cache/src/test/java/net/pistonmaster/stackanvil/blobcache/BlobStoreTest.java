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
package net.pistonmaster.stackanvil.blobcache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BlobStoreTest {
    @Test
    void readsProtectTheMostRecentEntryFromEviction() {
        final var store = new BlobStore(2);
        store.put(1, new byte[]{1});
        store.put(2, new byte[]{2});
        store.read(1)[0] = 9;
        store.put(3, new byte[]{3});
        assertArrayEquals(new byte[]{1}, store.read(1));
        assertNull(store.read(2));
        assertArrayEquals(new byte[]{3}, store.read(3));
    }
}
