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
package net.pistonmaster.stackanvil.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;

/** Distributes each stack across the still-open ingredients in native priority order. */
public final class IngredientRounds {
    private IngredientRounds() { }

    public record Supply<T>(int amount, List<Integer> ingredients, List<T> sources) {
        public Supply {
            ingredients = List.copyOf(ingredients);
            sources = List.copyOf(sources);
        }
    }

    private static final class Group<T> {
        final List<Integer> ingredients;
        final List<T> sources;
        int amount;

        Group(Supply<T> supply) {
            ingredients = supply.ingredients();
            sources = supply.sources();
            amount = supply.amount();
        }
    }

    public record IngredientCount<T>(int amount, List<T> sources) {
        public IngredientCount { sources = List.copyOf(sources); }
    }

    public record Result<T>(int count, List<List<IngredientCount<T>>> rounds) {
        public Result { rounds = rounds.stream().map(List::copyOf).toList(); }
    }

    public static <T> Result<T> count(int ingredientCount, IntPredicate empty, List<Supply<T>> supplies) {
        final List<Group<T>> ordered = supplies.stream().map(Group::new).toList();
        int count = 0;
        final List<List<IngredientCount<T>>> rounds = new ArrayList<>();
        while (true) {
            final int[] amounts = new int[ingredientCount];
            final List<Group<T>> choices = new ArrayList<>(Collections.nCopies(ingredientCount, null));
            final List<List<T>> locations = new ArrayList<>(ingredientCount);
            for (int index = 0; index < ingredientCount; index++) {
                locations.add(new ArrayList<>());
            }
            for (final Group<T> group : ordered) {
                if (group.amount <= 0) {
                    continue;
                }
                final List<Integer> open = group.ingredients.stream()
                        .filter(index -> amounts[index] == 0).toList();
                if (open.isEmpty()) {
                    continue;
                }
                final int quotient = group.amount / open.size();
                int remainder = group.amount % open.size();
                for (final int index : open) {
                    final int assigned = quotient + (remainder > 0 ? 1 : 0);
                    if (remainder > 0) {
                        remainder--;
                    }
                    choices.set(index, group);
                    amounts[index] += assigned;
                    if (assigned != 0) {
                        locations.get(index).addAll(group.sources);
                    }
                }
            }
            int minimum = Integer.MAX_VALUE;
            boolean anyActive = false;
            final List<IngredientCount<T>> round = new ArrayList<>(ingredientCount);
            for (int index = 0; index < ingredientCount; index++) {
                round.add(new IngredientCount<>(amounts[index], locations.get(index)));
                if (!empty.test(index)) {
                    anyActive = true;
                    minimum = Math.min(minimum, amounts[index]);
                }
            }
            if (!anyActive) {
                throw new IllegalArgumentException("Native recipe counting requires a nonempty ingredient");
            }
            rounds.add(round);
            if (minimum <= 0) {
                return new Result<>(count, rounds);
            }
            count += minimum;
            for (int index = 0; index < ingredientCount; index++) {
                if (!empty.test(index)) {
                    choices.get(index).amount -= minimum;
                }
            }
        }
    }

}
