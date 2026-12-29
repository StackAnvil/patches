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
package net.pistonmaster.stackanvil.containers;

import java.util.function.IntPredicate;

public final class BundleLayout {

    private BundleLayout() {
    }

    @FunctionalInterface
    public interface SlotPair {
        boolean test(int source, int destination);
    }

    /** Merge compatible stacks before compacting occupied slots. Callbacks see each preceding move. */
    public static void compact(int size, IntPredicate empty, SlotPair mergeable, SlotPair move) {
        for (int first = 0; first < size; first++) {
            if (empty.test(first)) {
                continue;
            }
            for (int next = first + 1; next < size; next++) {
                if (!empty.test(next) && mergeable.test(next, first)
                        && !move.test(next, first)) {
                    break;
                }
            }
        }
        int target = 0;
        for (int slot = 0; slot < size; slot++) {
            if (empty.test(slot)) {
                continue;
            }
            if (slot != target && !move.test(slot, target)) {
                break;
            }
            target++;
        }
    }

    /** Insert at the first viable slot, moving merged contents to the end of the occupied range. */
    public static boolean insert(int size, IntPredicate empty, IntPredicate mergeable, IntPredicate insert, SlotPair swap) {
        for (int slot = 0; slot < size; slot++) {
            if (!empty.test(slot) && mergeable.test(slot)) {
                if (!insert.test(slot)) {
                    return false;
                }
                // Native insertion moves a merged entry through adjacent occupied physical slots.
                for (int next = slot + 1; next < size && !empty.test(next); next++) {
                    if (!swap.test(next - 1, next)) {
                        return false;
                    }
                }
                return true;
            }
            if (empty.test(slot)) {
                return insert.test(slot);
            }
        }
        return false;
    }
}
