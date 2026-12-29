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
package net.pistonmaster.stackanvil.commands;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public final class CommandTree {

    private CommandTree() {
    }

    /** Assign wire indices in breadth-first order, keeping redirects and cycles by identity. */
    public static <T> Map<T, Integer> indices(final T root, final Function<T, ? extends Collection<? extends T>> children,
                                               final Function<T, T> redirect) {
        final Map<T, Integer> nodes = new IdentityHashMap<>();
        final var queue = new ArrayDeque<T>();
        queue.add(root);
        while (!queue.isEmpty()) {
            final T node = queue.removeFirst();
            if (nodes.putIfAbsent(node, nodes.size()) != null) continue;
            queue.addAll(children.apply(node));
            final T target = redirect.apply(node);
            if (target != null) queue.add(target);
        }
        return nodes;
    }

    public static String literal(final Set<String> values, final boolean soft, final boolean constrained) {
        if (soft || constrained || values.size() != 1) return null;
        final String value = values.iterator().next();
        return value.isEmpty() || value.chars().anyMatch(Character::isWhitespace) ? null : value;
    }

    public static boolean matchesMarker(final String marker, final String prefix) {
        return marker.startsWith(prefix) || marker.startsWith(prefix, marker.indexOf(':') + 1);
    }

    /** Record all positions where an overload may terminate, including a fully optional command. */
    public static <T> BitSet terminals(final T[] parameters, final Predicate<T> optional) {
        final BitSet result = new BitSet();
        result.set(parameters.length);
        boolean allOptional = true;
        for (int i = 0; i < parameters.length; i++) {
            if (optional.test(parameters[i])) {
                if (i > 0) result.set(i);
            } else allOptional = false;
        }
        if (allOptional) result.set(0);
        return result;
    }
}
