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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BlobRequestsTest {
    @Test
    void evictionDuringARequestDoesNotLoseEarlierSections() {
        final var store = new BlobStore(1);
        store.put(1, new byte[]{1});
        final var requests = new BlobRequests(store::contains, store::read);
        final var reader = requests.getBlob(true, 1, 2);
        requests.accept(Map.of(2L, new byte[]{2}), bytes -> bytes[0], store::put);
        assertFalse(store.contains(1));
        assertArrayEquals(new byte[]{1, 2}, reader.join());
    }

    @Test
    void sharesMissesAndValidatesBeforeWakingAnyReader() {
        final var store = new HashMap<Long, byte[]>();
        final var requests = new BlobRequests(store::containsKey, store::get);
        final var first = requests.getBlob(true, 1, 2, 1);
        final var second = requests.getBlob(true, 2);
        requests.flush((missing, hits) -> assertEquals(List.of(1L, 2L), missing));
        assertThrows(IllegalStateException.class, () -> requests.accept(
                Map.of(1L, new byte[]{1}, 2L, new byte[]{3}), bytes -> bytes[0], store::put));
        assertTrue(store.isEmpty());
        assertFalse(second.isDone());
        requests.accept(Map.of(1L, new byte[]{1}, 2L, new byte[]{2}), bytes -> bytes[0], store::put);
        assertArrayEquals(new byte[]{1, 2, 1}, first.join());
        assertArrayEquals(new byte[]{2}, second.join());
    }
}
