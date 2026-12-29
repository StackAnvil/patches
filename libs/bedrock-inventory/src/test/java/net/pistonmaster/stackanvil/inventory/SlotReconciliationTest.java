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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class SlotReconciliationTest {
    @Test
    void rollbackPreservesNewerAndAcknowledgedItems() {
        final var current = new ArrayList<>(List.of("after", "after", "server", "after"));
        SlotReconciliation.reconcile(new int[]{0, 1, 2, 3}, i -> i != 3, i -> "before", i -> "after",
                current::get, current::set, Set.of(1), Set.of(), true, true);
        assertEquals(List.of("before", "after", "server", "after"), current);
    }
}
