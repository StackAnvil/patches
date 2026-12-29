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
package net.pistonmaster.stackanvil.jsonui;

import java.util.HashSet;
import java.util.function.Function;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Check view references in declaration order before selecting a HUD branch. */
public final class HudBindings {
    private HudBindings() {}

    private static final Pattern BINDING_REFERENCE = Pattern.compile("[#$][A-Za-z_][A-Za-z0-9_]*");

    public record Binding(String name, String collection, boolean view, String source, String control, String target) {}

    public static <T> boolean supported(Iterable<T> bindings, Function<T, Binding> decode,
                                        Map<String, ?> values, Predicate<String> ownsCollection) {
        final Set<String> bound = new HashSet<>();
        for (final T entry : bindings) {
            final Binding binding = decode.apply(entry);
            if (binding.view()) {
                if (binding.source().isEmpty() || binding.control().isEmpty()
                        && !viewSourceKnown(binding.source(), values, bound)) return false;
            } else if (!binding.collection().isEmpty() ? !ownsCollection.test(binding.collection())
                    : binding.name().isEmpty() || !values.containsKey(binding.name())
                    && !knownExpression(binding.name(), values)) {
                return false;
            }
            bound.add(binding.target());
        }
        return true;
    }

    private static boolean viewSourceKnown(final String expression, final Map<String, ?> values, final Set<String> bound) {
        final var references = BINDING_REFERENCE.matcher(expression);
        while (references.find()) {
            final String reference = references.group();
            if (!values.containsKey(reference) && !bound.contains(reference)) {
                return false;
            }
        }
        return true;
    }

    private static boolean knownExpression(final String expression, final Map<String, ?> values) {
        final var references = BINDING_REFERENCE.matcher(expression);
        boolean referenced = false;
        while (references.find()) {
            if (!values.containsKey(references.group())) {
                return false;
            }
            referenced = true;
        }
        return referenced && expression.startsWith("(");
    }
}
