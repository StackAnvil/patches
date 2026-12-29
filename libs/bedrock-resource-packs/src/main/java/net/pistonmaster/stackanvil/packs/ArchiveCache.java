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

package net.pistonmaster.stackanvil.packs;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

public final class ArchiveCache<T> {
    private final Map<String, Entry<T>> entries = new LinkedHashMap<>(4, .75F, true);
    private final long budget;
    private final int maxEntries;
    private final ToLongFunction<T> weightOf;
    private long retained;

    public ArchiveCache(long budget, int maxEntries, ToLongFunction<T> weightOf) {
        if (budget < 0 || maxEntries < 0) throw new IllegalArgumentException("Invalid archive limits");
        this.budget = budget;
        this.maxEntries = maxEntries;
        this.weightOf = weightOf;
    }

    public T load(final String key, final Loader<T> loader, final boolean cacheable) throws IOException {
        if (!cacheable) return loader.load();
        synchronized (this.entries) {
            final Entry<T> cached = this.entries.get(key);
            if (cached != null) return cached.archive;
        }
        final T archive = loader.load();
        final long weight = weightOf.applyAsLong(archive);
        if (weight < 0 || weight > this.budget) return archive;
        synchronized (this.entries) {
            // Another consumer can finish decoding the same pack while we are outside the lock.
            final Entry<T> cached = this.entries.get(key);
            if (cached != null) return cached.archive;
            this.entries.put(key, new Entry<>(archive, weight));
            this.retained += weight;
            final var eldest = this.entries.values().iterator();
            while (this.retained > this.budget || this.entries.size() > this.maxEntries) {
                this.retained -= eldest.next().weight;
                eldest.remove();
            }
        }
        return archive;
    }

    @FunctionalInterface
    public interface Loader<T> {
        T load() throws IOException;
    }

    private record Entry<T>(T archive, long weight) { }
}
