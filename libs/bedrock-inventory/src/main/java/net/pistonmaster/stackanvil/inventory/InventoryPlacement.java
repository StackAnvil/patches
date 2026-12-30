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

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

public final class InventoryPlacement {

    public interface Offer<T> {
        Ingredient<T> first();
        Ingredient<T> second();
        int maxUses();
        int uses();
    }

    public interface Ingredient<T> {
        T item();
        boolean matches(T candidate);
    }

    private InventoryPlacement() {
    }

    public static <T extends InventoryStack<T>> Plan<T> plan(final Offer<T> offer, final T[] inputs,
                            final T[] inventory, final ToIntFunction<T> maxStack) {
        final T[] nextInputs = copy(inputs);
        final T[] nextInventory = copy(inventory);
        final List<Transfer> transfers = new ArrayList<>();
        for (int input = 0; input < 2; input++) {
            final Ingredient<T> ingredient = input == 0 ? offer.first() : offer.second();
            final T item = inputs[input];
            if (!item.isEmpty() && !hasStackId(item)) {
                return null;
            }
            if (item.isEmpty() || ingredient != null && ingredient.matches(item)) {
                continue;
            }
            final ReturnedInput<T> returned = returnInput(item, inventory, maxStack, false);
            if (returned == null) {
                return null;
            }
            for (final ReturnTransfer transfer : returned.transfers()) {
                transfers.add(new Transfer(false, input, transfer.destination(), transfer.amount()));
            }
            nextInputs[input] = item.emptyStack();
            // Wait for authoritative IDs before returning another input into
            // a destination that this request has just created.
            return new Plan<>(List.copyOf(transfers), nextInputs, returned.inventory(), true);
        }

        final int limit = Math.min(255, Math.max(0, offer.maxUses() - offer.uses()));
        int crafts = limit;
        final int[] targets = new int[2];
        for (int input = 0; input < 2; input++) {
            final Ingredient<T> ingredient = input == 0 ? offer.first() : offer.second();
            if (ingredient == null) {
                continue;
            }
            int available = inputs[input].amount();
            for (final T item : inventory) {
                if (canSpend(item) && matchesInto(ingredient, item, inputs[input])) {
                    available += item.amount();
                }
            }
            targets[input] = Math.min(available, maxStack.applyAsInt(ingredient.item()));
            crafts = Math.min(crafts, available / ingredient.item().amount());
            crafts = Math.min(crafts, maxStack.applyAsInt(ingredient.item()) / ingredient.item().amount());
        }
        if (offer.second() != null && offer.first().matches(offer.second().item())
                && offer.second().matches(offer.first().item())) {
            int shared = inputs[0].amount() + inputs[1].amount();
            for (final T item : inventory) {
                if (canSpend(item) && offer.first().matches(item)) {
                    shared += item.amount();
                }
            }
            crafts = Math.min(crafts, shared / (offer.first().item().amount() + offer.second().item().amount()));
            targets[0] = Math.max(inputs[0].amount(), crafts * offer.first().item().amount());
            targets[1] = Math.max(inputs[1].amount(), crafts * offer.second().item().amount());
        }

        boolean repeat = false;
        // Fill the more constrained ingredient first when only it requires NBT.
        final int[] order = offer.second() != null && offer.second().item().tag() != null
                && offer.first().item().tag() == null ? new int[]{1, 0} : new int[]{0, 1};
        for (final int input : order) {
            final Ingredient<T> ingredient = input == 0 ? offer.first() : offer.second();
            if (ingredient == null) {
                continue;
            }
            final int required = targets[input];
            final int missing = required - nextInputs[input].amount();
            if (missing <= 0) {
                continue;
            }
            int source = -1;
            for (int slot = 0; slot < nextInventory.length; slot++) {
                final T item = nextInventory[slot];
                if (canSpend(item) && matchesInto(ingredient, item, nextInputs[input])
                        && (source < 0 || item.amount() > nextInventory[source].amount())) {
                    source = slot;
                }
            }
            if (source < 0) {
                continue;
            }
            final T item = nextInventory[source];
            final int amount = Math.min(missing, item.amount());
            transfers.add(new Transfer(true, source, input, amount));
            final T placed = nextInputs[input].isEmpty() ? item.copy() : nextInputs[input].copy();
            placed.setAmount(nextInputs[input].amount() + amount);
            nextInputs[input] = placed;
            nextInventory[source] = remaining(item, amount);
            repeat |= amount < missing;
        }
        return new Plan<>(List.copyOf(transfers), nextInputs, nextInventory, repeat);
    }

    public static <T extends InventoryStack<T>> ReturnedInput<T> returnInput(final T item, final T[] inventory,
                                           final ToIntFunction<T> maxStack, final boolean dropOverflow) {
        return returnInput(item, inventory, maxStack, dropOverflow, true);
    }

    /** Client-managed menus balance physical stacks directly, without stack request IDs. */
    public static <T extends InventoryStack<T>> ReturnedInput<T> returnLegacyInput(final T item, final T[] inventory,
                                                                                   final ToIntFunction<T> maxStack) {
        return returnInput(item, inventory, maxStack, true, false);
    }

    private static <T extends InventoryStack<T>> ReturnedInput<T> returnInput(final T item, final T[] inventory,
            final ToIntFunction<T> maxStack, final boolean dropOverflow, final boolean requireStackIds) {
        if (requireStackIds && !hasStackId(item)) {
            return null;
        }
        final T[] next = copy(inventory);
        final List<ReturnTransfer> transfers = new ArrayList<>();
        int remaining = item.amount();
        for (final boolean merge : new boolean[]{true, false}) {
            for (int slot = 0; slot < next.length && remaining > 0; slot++) {
                final T target = next[slot];
                if (merge ? target.isEmpty() || target.isDifferent(item) || requireStackIds && !hasStackId(target) : !target.isEmpty()) {
                    continue;
                }
                final int amount = Math.min(remaining, maxStack.applyAsInt(item) - target.amount());
                if (amount <= 0) {
                    continue;
                }
                transfers.add(new ReturnTransfer(slot, amount));
                final T placed = target.isEmpty() ? item.copy() : target.copy();
                placed.setAmount(target.amount() + amount);
                next[slot] = placed;
                remaining -= amount;
            }
        }
        return remaining > 0 && !dropOverflow ? null : new ReturnedInput<>(List.copyOf(transfers), next, remaining);
    }

    private static <T extends InventoryStack<T>> boolean canSpend(final T item) {
        return hasStackId(item) && item.itemLockMode() == 0;
    }

    private static <T extends InventoryStack<T>> boolean hasStackId(final T item) {
        return item.netId() != null && item.netId() != 0;
    }

    private static <T extends InventoryStack<T>> boolean matchesInto(final Ingredient<T> ingredient,
                                       final T item, final T target) {
        return ingredient.matches(item) && (target.isEmpty() || !target.isDifferent(item));
    }

    private static <T extends InventoryStack<T>> T[] copy(final T[] items) {
        final T[] copies = items.clone();
        for (int i = 0; i < items.length; i++) {
            copies[i] = items[i].copy();
        }
        return copies;
    }

    private static <T extends InventoryStack<T>> T remaining(final T item, final int amount) {
        final T copy = item.copy();
        copy.setAmount(item.amount() - amount);
        return copy.isEmpty() ? item.emptyStack() : copy;
    }

    public record ReturnTransfer(int destination, int amount) { }

    public record ReturnedInput<T>(List<ReturnTransfer> transfers, T[] inventory, int dropped) { }

    public record Transfer(boolean fromInventory, int source, int destination, int amount) {
    }

    public record Plan<T>(List<Transfer> transfers, T[] inputs, T[] inventory, boolean repeat) {
    }

}
