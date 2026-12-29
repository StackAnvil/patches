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

package net.pistonmaster.stackanvil.molang;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * An immutable query map that reads a few frame-specific values before a shared base map.
 *
 * <p>Each rendered actor builds many frames per draw, such as one per equipment slot. Those frames differ from the
 * actor's queries in only a few entries, so copying the full query map for each one dominated render time. Lookups
 * check the top layer first. A layer can also hide base keys that the frame no longer answers. Iteration, which Molang
 * evaluation does not need, merges the layers once on demand.
 */
public final class BedrockQueryLayer extends AbstractMap<String, Object> {
    private final Map<String, ?> base;
    private final Map<String, ?> top;
    private final Set<String> hidden;
    private Map<String, Object> merged;

    private BedrockQueryLayer(final Map<String, ?> base, final Set<String> hidden, final Map<String, ?> top) {
        this.base = base;
        this.hidden = hidden;
        this.top = top;
    }

    /** Returns {@code base} with {@code top} entries replacing equal keys. Neither map is retained mutably. */
    public static Map<String, Object> of(final Map<String, ?> base, final Map<String, ?> top) {
        final Map<String, ?> frozenBase = immutable(base);
        if (top.isEmpty()) return frozenBase instanceof BedrockQueryLayer layer ? layer : Map.copyOf(frozenBase);
        return new BedrockQueryLayer(frozenBase, Set.of(), Map.copyOf(top));
    }

    /**
     * Like {@link #of}, for a {@code top} map the caller built for this frame and does not change afterwards. It is
     * wrapped instead of copied, since actor frames build several of these maps for every rendered actor.
     */
    public static Map<String, Object> owning(final Map<String, ?> base, final Map<String, ?> top) {
        final Map<String, ?> frozenBase = immutable(base);
        if (top.isEmpty()) return frozenBase instanceof BedrockQueryLayer layer ? layer : Map.copyOf(frozenBase);
        return new BedrockQueryLayer(frozenBase, Set.of(), Collections.unmodifiableMap(top));
    }

    /**
     * Like {@link #owning}, but keys in {@code hidden} that {@code top} does not set are absent instead of read from
     * {@code base}. {@code hidden} must not change afterwards.
     */
    public static Map<String, Object> owning(final Map<String, ?> base, final Set<String> hidden, final Map<String, ?> top) {
        return new BedrockQueryLayer(immutable(base), hidden, Collections.unmodifiableMap(top));
    }

    /** Whether {@code queries} can be shared without a defensive copy. */
    public static boolean frozen(final Map<String, ?> queries) {
        return queries instanceof BedrockQueryLayer;
    }

    private static Map<String, ?> immutable(final Map<String, ?> map) {
        return map instanceof BedrockQueryLayer ? map : Map.copyOf(map);
    }

    @Override
    public Object get(final Object key) {
        final Object value = this.top.get(key);
        return value != null || this.hidden.contains(key) ? value : this.base.get(key);
    }

    @Override
    public boolean containsKey(final Object key) {
        return this.top.containsKey(key) || !this.hidden.contains(key) && this.base.containsKey(key);
    }

    @Override
    public boolean isEmpty() {
        return this.top.isEmpty() && this.merged().isEmpty();
    }

    @Override
    public int size() {
        return this.merged().size();
    }

    @Override
    public Set<Entry<String, Object>> entrySet() {
        return this.merged().entrySet();
    }

    private Map<String, Object> merged() {
        if (this.merged == null) {
            final Map<String, Object> merged = new HashMap<>(this.base);
            merged.keySet().removeAll(this.hidden);
            merged.putAll(this.top);
            this.merged = Map.copyOf(merged);
        }
        return this.merged;
    }
}
