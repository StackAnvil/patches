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
package net.pistonmaster.stackanvil.inventory;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class PendingRequestsTest {
    @Test
    void duplicateIdsRejectEntireBatchBeforeRetry() {
        var pending = new PendingRequests<Integer>();
        assertThrows(IllegalArgumentException.class, () -> pending.begin(List.of(1, 1), i -> i, i -> true, 10));
        pending.begin(List.of(2, 3), i -> i, i -> true, 20);
        assertEquals(3, pending.remove(3));
        assertFalse(pending.expired(24, 5));
        assertTrue(pending.expired(25, 5));
        assertEquals(2, pending.remove(2));
        assertTrue(pending.isEmpty());
    }
}
