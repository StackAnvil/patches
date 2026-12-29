/*
 * This file is part of ViaFabricPlus Bedrock - https://github.com/ViaVersionAddons/viafabricplus-bedrock
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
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

package net.pistonmaster.stackanvil.assets;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

public final class VanillaPacks {

    private VanillaPacks() {
    }

    private static final Pattern VERSION_PACK =
            Pattern.compile("vanilla_(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(?:\\.(0|[1-9][0-9]*))?");
    public static boolean packName(final String name) {
        if (name.equals("vanilla") || name.equals("vanilla_base")) return true;
        final var match = VERSION_PACK.matcher(name);
        if (!match.matches()) return false;
        try {
            for (int part = 1; part <= 3; part++)
                if (match.group(part) != null) Integer.parseInt(match.group(part));
            return true;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    public static final Comparator<String> PACK_ORDER =
            (left, right) -> {
                final int leftRank = rank(left), rightRank = rank(right);
                if (leftRank != rightRank) return Integer.compare(leftRank, rightRank);
                if (leftRank < 2) return 0;
                final String[] leftParts = left.substring("vanilla_".length()).split("\\.");
                final String[] rightParts = right.substring("vanilla_".length()).split("\\.");
                for (int part = 0; part < 3; part++) {
                    final int result =
                            Integer.compare(
                                    part < leftParts.length ? Integer.parseInt(leftParts[part]) : 0,
                                    part < rightParts.length
                                            ? Integer.parseInt(rightParts[part])
                                            : 0);
                    if (result != 0) return result;
                }
                return 0;
            };

    private static int rank(final String pack) {
        return pack.equals("vanilla") ? 0 : pack.equals("vanilla_base") ? 1 : 2;
    }

    /** Resolve later packs first. Null means the resource does not exist in that layer. */
    public static <L, T> T resolve(final List<L> layers, final String path, final BiFunction<L, String, T> lookup) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            final T resource = lookup.apply(layers.get(i), path);
            if (resource != null) return resource;
        }
        return null;
    }

    public static final class Cache<K, V> {
        private final LinkedHashMap<K, V> views = new LinkedHashMap<>(4, .75F, true);
        private final int limit;

        public Cache(final int limit) {
            if (limit <= 0) throw new IllegalArgumentException("Invalid view limit");
            this.limit = limit;
        }

        public V get(final K key) {
            return this.views.get(key);
        }

        public void put(final K key, final V view) {
            this.views.put(key, view);
            if (this.views.size() > this.limit) this.views.pollFirstEntry();
        }
    }
}
