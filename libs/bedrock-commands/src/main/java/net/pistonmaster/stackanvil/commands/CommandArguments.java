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

import java.util.Set;
import java.util.regex.Pattern;

public final class CommandArguments {

    private CommandArguments() {
    }

    private static final Pattern IDENTIFIER = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public static boolean isValid(final String value) {
        return IDENTIFIER.matcher(value).matches();
    }

    public static boolean shouldSuggest(final String remaining, final String candidate) {
        int i = 0;
        while (!candidate.startsWith(remaining, i)) {
            i = candidate.indexOf('_', i);
            if (i < 0) {
                return false;
            }
            i++;
        }

        return true;
    }

    public static boolean usesResourceLocations(final Set<String> values) {
        return values.stream().anyMatch(value -> value.indexOf(':') >= 0 || value.indexOf('/') >= 0)
                && values.stream().allMatch(CommandArguments::isValid);
    }

    /** Return the exclusive end of the selector or throw with the position of the error. */
    public static int targetEnd(final String input, final int start) {
        int cursor = start;
        int brackets = 0;
        boolean quoted = false;
        boolean escaped = false;

        while (cursor < input.length()) {
            final char character = input.charAt(cursor);
            if (!quoted && brackets == 0 && character == ' ') {
                break;
            }

            cursor++;
            if (escaped) {
                escaped = false;
            } else if (quoted && character == '\\') {
                escaped = true;
            } else if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && character == '[') {
                brackets++;
            } else if (!quoted && character == ']' && brackets > 0) {
                brackets--;
            }
        }

        if (cursor == start || brackets != 0 || quoted) {
            throw new InvalidTarget(cursor);
        }
        return cursor;
    }

    public static final class InvalidTarget extends IllegalArgumentException {
        private final int cursor;

        private InvalidTarget(final int cursor) {
            super("Invalid target at " + cursor);
            this.cursor = cursor;
        }

        public int cursor() {
            return this.cursor;
        }
    }

    public record Range(Integer minimum, Integer maximum, boolean negated) {
        public boolean contains(final int value) {
            return this.negated != ((this.minimum == null || value >= this.minimum) && (this.maximum == null || value <= this.maximum));
        }
    }

    public static Range range(final String token) {
        final boolean negated = token.startsWith("!");
        final String value = negated ? token.substring(1) : token;
        final int split = value.indexOf("..");
        if (split < 0) {
            final int exact = Integer.parseInt(value);
            return new Range(exact, exact, negated);
        }
        if (value.length() == 2) throw new IllegalArgumentException("Empty integer range");
        return new Range(split == 0 ? null : Integer.valueOf(value.substring(0, split)),
                split + 2 == value.length() ? null : Integer.valueOf(value.substring(split + 2)), negated);
    }
}
