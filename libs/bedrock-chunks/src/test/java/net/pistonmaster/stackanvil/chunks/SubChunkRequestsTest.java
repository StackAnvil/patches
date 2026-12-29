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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class SubChunkRequestsTest {
    @Test
    void teleportRequeuesDistantOffsetsAndSuppressesDuplicatesUntilCompletion() {
        var queue = new SubChunkRequests<Integer, Integer>(Integer::compare);
        queue.enqueue(150);
        queue.enqueue(3);
        queue.prepare(0, pos -> true, pos -> pos < 128);
        assertEquals(List.of(3), queue.take(8, () -> true));
        queue.enqueue(3);
        assertFalse(queue.hasReady());
        queue.prepare(150, pos -> true, pos -> true);
        assertEquals(List.of(150), queue.take(8, () -> true));
        queue.complete(3);
        queue.forget(pos -> pos == 150);
        assertTrue(queue.isEmpty());
    }
}
