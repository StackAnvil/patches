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

import java.util.HashMap;
import java.util.Map;

public final class RecipePlanning {

    private RecipePlanning() {
    }

    /** Prefer the most complete recipe. If none can be made, prefer the most matched positions. */
    public static final class Selection {
        private int bestCount = -1;
        private int bestPartial = -1;
        private int counted = -1;
        private int partial = -1;

        public void consider(final int index, final int minimum, final int matched) {
            if (minimum > this.bestCount) {
                this.bestCount = minimum;
                this.counted = index;
            }
            if (matched > this.bestPartial) {
                this.bestPartial = matched;
                this.partial = index;
            }
        }

        public int selected() {
            return this.bestCount > 0 ? this.counted : this.partial;
        }
    }

    /** Consume shared ingredient stacks in priority order, keeping counts across alternative recipes. */
    public static final class Production<K> {
        private final Map<K, Integer> available;
        private final Map<K, Integer> spent = new HashMap<>();
        private int outputs;
        private int crafts;

        public Production(final Map<K, Integer> available) {
            this.available = Map.copyOf(available);
        }

        public void allocate(int count, final int outputAmount, final Map<K, Integer> positions, final Map<K, Integer> consumption) {
            if (count <= 0 || positions.isEmpty()) return;
            for (final var entry : positions.entrySet()) {
                final K key = entry.getKey();
                final int remaining = this.available.getOrDefault(key, 0) - this.spent.getOrDefault(key, 0);
                count = Math.min(count, Math.max(0, remaining) / entry.getValue());
            }
            if (count == 0) return;
            this.outputs += count * outputAmount;
            this.crafts += count;
            for (final var entry : consumption.entrySet()) {
                this.spent.merge(entry.getKey(), count * entry.getValue(), Integer::sum);
            }
        }

        public int outputs() { return this.outputs; }
        public int crafts() { return this.crafts; }
    }
}
