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
package net.pistonmaster.stackanvil.creative;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import java.util.function.Function;

/** Wire group indices refer to the declarations left after registration. */
public record CreativeIndex<C, E>(Map<C, List<E>> categories, List<E> search) {
    public static <G> List<G> register(List<G> groups, ToIntFunction<G> category, Function<G, String> name) {
        record Key(int category, String name) {}
        final Set<Key> seen = new HashSet<>();
        return groups.stream().filter(group -> {
            final int id = category.applyAsInt(group);
            if (id < 1 || id > 5) return false;
            final String key = name.apply(group);
            return key.isEmpty() || seen.add(new Key(id, key));
        }).toList();
    }

    /** Read final item categories after all group assignments have been applied. */
    public static <C, E> CreativeIndex<C, E> build(List<List<E>> members, IntFunction<C> category,
                                                  List<E> entries, ToIntFunction<E> itemCategory) {
        final Map<C, List<E>> categories = new LinkedHashMap<>();
        for (int i = 0; i < members.size(); i++) {
            categories.computeIfAbsent(category.apply(i), ignored -> new ArrayList<>()).addAll(members.get(i));
        }
        categories.replaceAll((key, value) -> List.copyOf(value));
        return new CreativeIndex<>(Map.copyOf(categories), entries.stream().filter(entry -> {
            final int id = itemCategory.applyAsInt(entry);
            return id >= 1 && id <= 4;
        }).toList());
    }
}
