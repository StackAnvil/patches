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

import java.util.List;

import java.util.Map;
import java.util.IdentityHashMap;
import java.util.HashMap;

public final class QueryContext {
    /*
     * A frame's query map is immutable and replaced for the next frame. Scripts read the same queries many times per
     * frame through the same parsed name instances, so each name resolves once per query map.
     */
    private final Map<String, Object> resolvedQueries = new IdentityHashMap<>();
    // Emitters hand every particle a new query map each frame, and most particles never read a query, so the
    // cache empties only when a query is read under a new map.
    private Map<String, ?> resolvedSource = Map.of();
    private static final Object NO_QUERY = new Object();

    public Object resolve(final Map<String, ?> queries, final String name) {
        if (this.resolvedSource != queries) {
            this.resolvedQueries.clear();
            this.resolvedSource = queries;
        }
        Object value = this.resolvedQueries.get(name);
        if (value == null) {
            value = queries.get(name);
            if (this.resolvedQueries.size() < 1024) this.resolvedQueries.put(name, value == null ? NO_QUERY : value);
            return value;
        }
        return value == NO_QUERY ? null : value;
    }

    public static Map<String, ?> overlay(Map<String, ?> base, Map<String, ?> additions) {
        Map<String, Object> merged = new HashMap<>(base);
        merged.putAll(additions);
        return Map.copyOf(merged);
    }

    /** Resolve frame clocks and evaluate host functions with already evaluated MoLang arguments. */
    public static Object evaluate(String name, Object supplied, List<Object> arguments, float time, float elapsed,
                                  float delta, float lerp, Object defaultColor) {
        if (supplied instanceof Query query) return query.evaluate(arguments);
        return switch (name) {
            case "anim_time" -> time;
            case "life_time" -> supplied == null ? elapsed : supplied;
            case "delta_time" -> delta;
            case "key_frame_lerp_time" -> lerp;
            case "spellcolor" -> supplied == null ? defaultColor : supplied;
            default -> supplied == null ? 0F : supplied;
        };
    }

    @FunctionalInterface
    public interface Query {
        Object evaluate(List<Object> arguments);
    }
}
