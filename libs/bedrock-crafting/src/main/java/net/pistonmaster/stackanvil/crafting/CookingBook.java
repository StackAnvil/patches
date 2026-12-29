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


import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** The pinned native cooking book sorts signed priorities and can reorder equal priorities. */
public final class CookingBook {

    private CookingBook() { }

    /** Native registry keys use unsigned UTF-8 byte order, independently of packet arrival. */
    public static <T> List<T> registryOrder(final List<T> entries, final Function<T, String> identity) {
        final List<RegistryEntry<T>> result = new ArrayList<>(entries.size());
        for (final T entry : entries) {
            result.add(new RegistryEntry<>(entry, identity.apply(entry).getBytes(StandardCharsets.UTF_8)));
        }
        result.sort((first, second) -> Arrays.compareUnsigned(first.key, second.key));
        for (int index = 1; index < result.size(); index++) {
            if (Arrays.equals(result.get(index - 1).key, result.get(index).key)) {
                throw new IllegalArgumentException("Ambiguous native cooking registry identity");
            }
        }
        return result.stream().map(RegistryEntry::entry).toList();
    }

    /** Unlocks and output deduplication precede the native priority sort. */
    public static <T> List<T> bookOrder(final List<T> entries, final Function<T, String> identity,
                                       final Predicate<T> unlocked, final Function<T, String> outputName,
                                       final ToIntFunction<T> priority) {
        final Set<String> outputs = new HashSet<>();
        return sorted(registryOrder(entries, identity).stream()
                .filter(entry -> unlocked.test(entry) && outputs.add(outputName.apply(entry))).toList(), priority);
    }

    public static <T> List<T> sorted(final List<T> entries, final ToIntFunction<T> priority) {
        return RecipeSort.sorted(entries, Comparator.comparingInt(priority));
    }

    private record RegistryEntry<T>(T entry, byte[] key) { }

}
