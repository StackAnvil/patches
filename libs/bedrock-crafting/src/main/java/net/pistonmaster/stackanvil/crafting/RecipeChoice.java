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

import java.util.List;
import java.util.function.ToIntFunction;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public final class RecipeChoice {

    private RecipeChoice() {
    }

    public static <C, I> int select(List<C> candidates, boolean workbench, Predicate<C> requiresTable,
                                     ToIntFunction<C> size, BiPredicate<C, Integer> empty,
                                     BiFunction<C, Integer, List<I>> firstRound, ToIntFunction<I> amount) {
        final RecipePlanning.Selection selection = new RecipePlanning.Selection();
        for (int index = 0; index < candidates.size(); index++) {
            final var candidate = candidates.get(index);
            if (requiresTable.test(candidate) && !workbench) {
                continue;
            }
            final int ingredientCount = size.applyAsInt(candidate);
            if (IntStream.range(0, ingredientCount).allMatch(position -> empty.test(candidate, position))) {
                continue;
            }
            final var round = firstRound.apply(candidate, ingredientCount);
            int minimum = Integer.MAX_VALUE;
            int matched = 0;
            for (int position = 0; position < round.size(); position++) {
                if (!empty.test(candidate, position)) {
                    minimum = Math.min(minimum, amount.applyAsInt(round.get(position)));
                    if (amount.applyAsInt(round.get(position)) > 0) {
                        matched++;
                    }
                }
            }
            selection.consider(index, minimum, matched);
        }
        return selection.selected();
    }
}
