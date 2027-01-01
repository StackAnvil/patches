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
package net.pistonmaster.stackanvil.chunks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class EarlyChunksTest {
    @Test
    void expandingRadiusReleasesNearbyChunksOnceAndKeepsTheTeleportDestination() {
        var chunks = new EarlyChunks();
        chunks.keep(-6, 0, new byte[]{1});
        chunks.keep(100, 10, new byte[]{2});
        chunks.keep(7, 0, new byte[]{3});
        var nearby = chunks.takeNewlyLoadable((x, z) -> ChunkWindow.contains(x, z, 0, 0, 7));
        assertEquals(2, nearby.size());
        assertArrayEquals(new byte[]{1}, nearby.getFirst());
        assertArrayEquals(new byte[]{3}, nearby.getLast());
        var remaining = chunks.takeLoadable((x, z) -> true);
        assertEquals(1, remaining.size());
        assertArrayEquals(new byte[]{2}, remaining.getFirst());
    }

    @Test
    void replacesNegativeChunkAndDrainsOnlyLoadablePackets() {
        var chunks = new EarlyChunks();
        chunks.keep(-1, -3, new byte[]{1});
        chunks.keep(-1, -3, new byte[]{2});
        chunks.keep(1, 3, new byte[]{3});
        var packets = chunks.takeLoadable((x, z) -> x == -1 && z == -3);
        assertEquals(1, packets.size());
        assertArrayEquals(new byte[]{2}, packets.getFirst());
        assertTrue(chunks.takeLoadable((x, z) -> true).isEmpty());
    }
}
