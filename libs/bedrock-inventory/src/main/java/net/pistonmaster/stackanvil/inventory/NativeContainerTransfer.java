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

import java.util.function.BiPredicate;
import java.util.function.IntPredicate;

/** The ordinary container_items count-one action, independent of inventory authority. */
public final class NativeContainerTransfer {

    public static <T extends InventoryStack<T>> Plan<T> plan(final T source, final T[] inventory,
                            final int maximumStackSize, final BiPredicate<T, T> canMerge,
                            final IntPredicate destinationAllowed) {
        if (inventory.length != 36 || maximumStackSize < 1 || maximumStackSize > 255) {
            throw new IllegalArgumentException("Unsupported native inventory provider");
        }
        if (source.isEmpty()) {
            return null;
        }
        // Native combined provider order is hotbar 0..8, then inventory 9..35.
        for (final boolean merge : new boolean[] {true, false}) {
            for (int slot = 0; slot < inventory.length; slot++) {
                final T destination = inventory[slot];
                if (!destinationAllowed.test(slot)) {
                    continue;
                }
                if (merge ? destination.isEmpty() || !canMerge.test(source, destination)
                        || destination.amount() >= maximumStackSize : !destination.isEmpty()) {
                    continue;
                }
                return new Plan<>(slot, source.copy(), destination.copy());
            }
        }
        return null;
    }

    private NativeContainerTransfer() { }

    public record Plan<T extends InventoryStack<T>>(int destinationSlot, T sourceBefore, T destinationBefore) {

        public T sourceAfter() {
            if (this.sourceBefore.amount() == 1) {
                return this.sourceBefore.emptyStack();
            }
            final T result = this.sourceBefore.copy();
            result.setAmount(result.amount() - 1);
            return result;
        }

        public T destinationAfter() {
            final T result = this.destinationBefore.isEmpty()
                    ? this.sourceBefore.copy() : this.destinationBefore.copy();
            result.setAmount(this.destinationBefore.amount() + 1);
            return result;
        }

    }

}
