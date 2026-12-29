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

package net.pistonmaster.stackanvil.particles;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/** Manual child handles stay initialized after retirement and expire with their owning emitter. */
public final class BedrockParticleChildren<K, T> {
    private final Map<K, Entry<T>> children = new HashMap<>();
    private final List<Entry<T>> order = new ArrayList<>();
    private final ToLongFunction<K> hash;
    private int buckets = 8;

    public BedrockParticleChildren(final ToLongFunction<K> hash) { this.hash = hash; }

    public Resolution<T> acquire(final K key, final Predicate<T> registered, final Supplier<T> factory) {
        Entry<T> entry = this.children.get(key);
        if (entry == null) {
            entry = new Entry<>(this.hash.applyAsLong(key));
            if (this.children.size() == this.buckets) this.grow();
            this.insert(entry);
            this.children.put(key, entry);
        }
        if (entry.initialized) {
            final T child = entry.child.get();
            if (child != null && registered.test(child)) return new Resolution<>(child, false);
            entry.child.clear();
            return new Resolution<>(null, false);
        }
        final T child = factory.get();
        if (child != null) {
            entry.child = new WeakReference<>(child);
            entry.initialized = true;
        }
        return new Resolution<>(child, child != null);
    }

    public void discard(final K key, final T child) {
        final Entry<T> entry = this.children.get(key);
        if (entry != null && entry.child.get() == child) {
            entry.child.clear();
            entry.initialized = false;
        }
    }

    public void retire(final Predicate<T> registered, final Consumer<T> expire) {
        try {
            for (final Entry<T> entry : this.order) {
                final T child = entry.child.get();
                if (child != null && registered.test(child)) expire.accept(child);
            }
        } finally {
            this.children.clear();
            this.order.clear();
            this.buckets = 8;
        }
    }

    private void grow() {
        this.buckets *= this.buckets < 512 ? 8 : 2;
        final var previous = List.copyOf(this.order);
        this.order.clear();
        previous.forEach(this::insert);
    }

    private void insert(final Entry<T> entry) {
        final long bucket = entry.hash & (this.buckets - 1);
        int index = 0;
        while (index < this.order.size() && (this.order.get(index).hash & (this.buckets - 1)) != bucket) index++;
        this.order.add(index, entry);
    }

    private static final class Entry<T> {
        private final long hash;
        private WeakReference<T> child = new WeakReference<>(null);
        private boolean initialized;

        private Entry(final long hash) { this.hash = hash; }
    }

    public record Resolution<T>(T child, boolean created) {}
}
