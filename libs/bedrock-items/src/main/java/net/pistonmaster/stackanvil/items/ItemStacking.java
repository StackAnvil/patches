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
package net.pistonmaster.stackanvil.items;

import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.Function;
import java.util.function.BiPredicate;

public final class ItemStacking {

    private ItemStacking() {
    }

    public static boolean stackable(int maximum, boolean damageable, boolean unbreakable, short damage) {
        return maximum >= 2 && (!damageable || unbreakable || damage <= 0);
    }

    public static <T> boolean canMerge(T source, T destination, Predicate<T> empty, ToIntFunction<T> identifier,
                                       Predicate<T> stackable, boolean stackedByData,
                                       Function<T, Short> auxiliary, BiPredicate<T, T> sameData) {
        if (source == null || destination == null || empty.test(source) || empty.test(destination)
                || identifier.applyAsInt(source) != identifier.applyAsInt(destination) || stackable == null
                || !stackable.test(destination)) {
            return false;
        }
        if (stackedByData) {
            final Short sourceAuxiliary = auxiliary.apply(source);
            final Short destinationAuxiliary = auxiliary.apply(destination);
            if (sourceAuxiliary == null || !sourceAuxiliary.equals(destinationAuxiliary)) {
                return false;
            }
        }
        return sameData.test(source, destination);
    }
}
