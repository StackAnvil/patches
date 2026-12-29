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
package net.pistonmaster.stackanvil.forms;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.Map;

/** Variable names and counters belong to the server. Screen paths select the corresponding scalar. */
public final class FormDataStore {

    private final NavigableMap<String, Variable> variables = new TreeMap<>();

    public void put(String name, Object value, long count) {
        variables.put(name, new Variable(value, count));
    }

    public void remove(String name) {
        variables.remove(name);
    }

    private static String name(final String dataStore, final String property, final String path) {
        return dataStore + "." + property + (path.isEmpty() ? "" : "." + path);
    }

    public Object get(final String dataStore, final String property, final String path) {
        final String name = name(dataStore, property, path);
        final Variable variable = this.variables.get(name);
        if (variable != null) {
            return variable.value();
        }

        // Collection bindings read the length and indexed children. Keep each child's own counter.
        final Variable length = this.variables.get(name + ".length");
        if (length == null || !(length.value() instanceof Number)) {
            return null;
        }
        final Map<String, Map<String, Object>> children = new HashMap<>();
        final String prefix = name + "[";
        for (final var entry : this.variables.tailMap(prefix).entrySet()) {
            final String key = entry.getKey();
            if (!key.startsWith(prefix)) {
                break;
            }
            final int end = key.indexOf("].", prefix.length());
            if (end < 0) {
                continue;
            }
            final String index = key.substring(prefix.length(), end);
            children.computeIfAbsent(index, ignored -> new HashMap<>()).put(key.substring(end + 2), entry.getValue().value());
        }
        final Map<String, Object> entries = new HashMap<>(children);
        entries.put("length", length.value());
        return entries;
    }

    public Update set(final String dataStore, final String property, final String path, final Object value) {
        final String name = name(dataStore, property, path);
        final Variable current = this.variables.get(name);
        if (current == null || value instanceof String text && text.getBytes(StandardCharsets.UTF_8).length > 5000) {
            return null;
        }
        final long next = current.count() == 0xFFFFFFFEL ? 0 : current.count() + 1;
        final var update = new Update(name, value, next);
        this.put(name, value, next);
        return update;
    }

    private record Variable(Object value, long count) { }

    public record Update(String name, Object value, long count) { }
}
