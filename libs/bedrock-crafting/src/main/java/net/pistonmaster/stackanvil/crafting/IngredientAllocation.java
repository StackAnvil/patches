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

import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.function.ToIntFunction;
import java.util.function.BiPredicate;

public final class IngredientAllocation {

    private IngredientAllocation() {
    }

    public record Take<S>(S slot, int count) {}

    /** Reserve from sources in order. A failed allocation never consumes a partial ingredient. */
    public static <S> List<Take<S>> plan(int required, Iterable<S> sources, ToIntFunction<S> available, BiPredicate<S, Integer> allowed) {
        if (required < 0) return null;
        Map<S, Integer> used = new HashMap<>();
        List<Take<S>> result = new ArrayList<>();
        for (S slot : sources) {
            if (required == 0) break;
            int amount = Math.min(required, available.applyAsInt(slot) - used.getOrDefault(slot, 0));
            if (amount <= 0) continue;
            if (!allowed.test(slot, amount)) return null;
            result.add(new Take<>(slot, amount));
            used.merge(slot, amount, Integer::sum);
            required -= amount;
        }
        return required == 0 ? List.copyOf(result) : null;
    }
}
