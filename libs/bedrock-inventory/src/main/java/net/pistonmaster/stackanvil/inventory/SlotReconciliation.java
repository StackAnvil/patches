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

import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

public final class SlotReconciliation {

    private SlotReconciliation() {
    }

    /** A server update or replaced menu always wins over a local prediction. */
    public static <T> boolean reconcile(final int[] slots, final IntPredicate eligible,
                                        final IntFunction<T> before, final IntFunction<T> after,
                                        final IntFunction<T> current, final BiConsumer<Integer, T> apply,
                                        final Set<Integer> acknowledged, final Set<Integer> redirected,
                                        final boolean reportedOnly, final boolean rollback) {
        boolean changed = false;
        for (final int slot : slots) {
            if (slot < 0 || !eligible.test(slot)) continue;
            if (rollback && (acknowledged.contains(slot) || !reportedOnly && !redirected.contains(slot))) continue;
            final T previous = before.apply(slot);
            final T predicted = after.apply(slot);
            if (Objects.equals(previous, predicted) || rollback && !Objects.equals(current.apply(slot), predicted)) continue;
            apply.accept(slot, rollback ? previous : predicted);
            changed = true;
        }
        return changed;
    }
}
