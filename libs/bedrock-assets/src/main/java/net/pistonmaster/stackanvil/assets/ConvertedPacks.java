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
package net.pistonmaster.stackanvil.assets;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/** Access-ordered converted resources. The host serializes changes with its pending conversion queue. */
public final class ConvertedPacks<T> {
    private final LinkedHashMap<String, T> entries = new LinkedHashMap<>(16, .75F, true);
    private final int limit;
    private final long budget;
    private final ToLongFunction<T> size;
    private long bytes;

    public ConvertedPacks(final int limit, final long budget, final ToLongFunction<T> size) {
        this.limit = limit;
        this.budget = budget;
        this.size = size;
    }

    public T get(final String key) {
        return this.entries.get(key);
    }

    public void remove(final String key, final T expected) {
        if (this.entries.remove(key, expected)) this.bytes -= this.size.applyAsLong(expected);
    }

    public void retain(final String key, final T pack) {
        final long weight = this.size.applyAsLong(pack);
        if (weight < 0) throw new IllegalArgumentException("Negative resource size");
        if (this.limit <= 0 || weight > this.budget) return;
        final T previous = this.entries.remove(key);
        if (previous != null) this.bytes -= this.size.applyAsLong(previous);
        while (this.entries.size() >= this.limit || this.bytes > this.budget - weight) {
            this.bytes -= this.size.applyAsLong(this.entries.pollFirstEntry().getValue());
        }
        this.entries.put(key, pack);
        this.bytes += weight;
    }

    public Collection<T> values() {
        return List.copyOf(this.entries.values());
    }

    public void clear() {
        this.entries.clear();
        this.bytes = 0;
    }

    public static long retainedBytes(final byte[] archive, final Map<String, Object> metadata) {
        long bytes = 256L + (archive == null ? 0 : archive.length);
        for (final Map.Entry<String, Object> entry : metadata.entrySet()) {
            bytes += 128L + 2L * entry.getKey().length();
            if (entry.getValue() instanceof String text) {
                bytes += 2L * text.length();
            }
        }
        return bytes;
    }
}
