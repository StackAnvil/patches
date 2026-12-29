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

import java.util.Set;
import java.util.HashSet;

public record StorageWeight(int modifier, int weight, int capacity) {
    private static final int MAX_ITEMS = 4096;
    private static final int MAX_DEPTH = 64;

    public static <T> StorageWeight resolve(T item, Source<T> source) {
        return resolve(item, source, new Work(), 0, new HashSet<>());
    }

    private static <T> StorageWeight resolve(final T item, final Source<T> source, final Work work,
                                                final int depth, final Set<Integer> path) {
        if (++work.items > MAX_ITEMS || depth > MAX_DEPTH) {
            work.incomplete = true;
            return null;
        }
        final Properties properties = source.properties(item);
        if (source.empty(item) || properties == null) {
            return null;
        }
        final int cached = source.cachedWeight(item);
        if (cached != 0) {
            return new StorageWeight(properties.modifier(), cached - properties.modifier(), properties.capacity());
        }
        final Integer identity = source.identity(item);
        if (identity == null) {
            return new StorageWeight(properties.modifier(), 0, properties.capacity());
        }
        if (!path.add(identity)) {
            work.incomplete = true;
            return null;
        }
        try {
            final T[] contents = source.contents(identity);
            if (contents == null) {
                return null;
            }
            int weight = 0;
            for (final T child : contents) {
                if (source.empty(child)) {
                    continue;
                }
                final var nested = resolve(child, source, work, depth + 1, path);
                if (work.incomplete) {
                    return null;
                }
                if (nested != null) {
                    // The native producer adds one storage weight, independently of its count byte.
                    weight += nested.modifier + nested.weight;
                } else {
                    final int maximum = source.maximum(child);
                    if (maximum <= 0 || maximum > 255) {
                        work.incomplete = true;
                        return null;
                    }
                    weight += source.amount(child) * (64 / maximum);
                }
            }
            return new StorageWeight(properties.modifier(), weight, properties.capacity());
        } finally {
            path.remove(identity);
        }
    }

    public record Properties(int modifier, int capacity) { }

    public interface Source<T> {
        Properties properties(T item);
        int cachedWeight(T item);
        Integer identity(T item);
        T[] contents(int identity);
        boolean empty(T item);
        int amount(T item);
        int maximum(T item);
    }

    private static final class Work {
        private int items;
        private boolean incomplete;
    }

}
