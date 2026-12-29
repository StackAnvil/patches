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

import java.util.function.BiConsumer;

import java.util.Map;

import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Shared validation and expression scanning for pack compilers and retained UI sessions. */
public final class UiProgram {
    private UiProgram() {}

    public static boolean safePath(final String path) {
        if (path.isEmpty() || path.length() > 256 || path.contains("..") || path.startsWith("/")
                || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0) {
            return false;
        }
        // Native resource names are UTF-8. Converted identifiers hash the original name.
        return path.codePoints().noneMatch(value -> Character.isISOControl(value) || Character.getType(value) == Character.SURROGATE);
    }

    public static String groupInput(final String input) {
        if (input.length() > 8192) {
            throw new IllegalArgumentException("UI expression is too long");
        }
        final ArrayList<StringBuilder> groups = new ArrayList<>();
        groups.add(new StringBuilder());
        int start = 0;
        int offset = 0;
        while (offset < input.length()) {
            final char first = input.charAt(start);
            if (start == offset) {
                if (Character.isWhitespace(first)) {
                    groups.getLast().append(first);
                    start = ++offset;
                } else if (first == '(') {
                    if (groups.size() >= 64) {
                        throw new IllegalArgumentException("UI expression is too deep");
                    }
                    groups.add(new StringBuilder());
                    start = ++offset;
                } else {
                    offset++;
                }
                continue;
            }

            if (first == '\'' || first == '"') {
                while (offset < input.length() && input.charAt(offset) != first) {
                    if (input.charAt(offset) == '\\') {
                        offset++;
                    }
                    offset++;
                }
                if (offset >= input.length()) {
                    throw new IllegalArgumentException("Unclosed UI string");
                }
                groups.getLast().append(input, start, ++offset);
            } else if ("=<>+-*/".indexOf(first) >= 0 || Character.isWhitespace(input.charAt(offset))
                    || "()$=<>+-*/".indexOf(input.charAt(offset)) >= 0) {
                // A ')' at token start is a pending token, not an immediate group close. It is discarded;
                // only a ')' at the next token boundary closes a group. Adjacent closers can therefore
                // group an expression differently from conventional parenthesis parsing.
                if (first != ')') {
                    groups.getLast().append(input, start, offset);
                }
            } else {
                offset++;
                continue;
            }

            if (offset < input.length() && input.charAt(offset) == ')') {
                if (groups.size() > 1) {
                    final StringBuilder completed = groups.removeLast();
                    groups.getLast().append('(').append(completed).append(')');
                } else {
                    groups.getLast().append(')');
                }
                offset++;
            }
            start = offset;
        }
        if (start < input.length() && input.charAt(start) != ')') {
            groups.getLast().append(input, start, input.length());
        }
        // The parser publishes the current group at end of input, including an unfinished inner group.
        return groups.getLast().toString();
    }

    public static Predicate<String> removedRows(final String path, final String collection, final String parent,
                                         final String factorySuffix, final int size) {
        final String prefix = path + "/";
        // Binding keys contain Scope.toString(), including enclosing row scopes for nested controls.
        final Pattern rowScope = Pattern.compile(Pattern.quote("Scope[collection=" + collection + ", index=")
                + "([0-9]+)" + Pattern.quote(", parent=" + parent + "]"));
        return key -> {
            if (!key.startsWith(prefix)) {
                return false;
            }
            final var row = rowScope.matcher(key);
            while (row.find()) {
                int suffix = row.end();
                while (suffix < key.length() && key.charAt(suffix) == ']') {
                    suffix++;
                }
                if (!key.substring(suffix).equals(factorySuffix)) {
                    continue;
                }
                try {
                    return Integer.parseInt(row.group(1)) >= size;
                } catch (final NumberFormatException invalid) {
                    return false;
                }
            }
            return false;
        };
    }

    /** Ignore malformed documents individually so later layers can still supply usable controls. */
    public static void compile(Map<String, byte[]> files, int limit, BiConsumer<String, byte[]> compiler) {
        for (var file : files.entrySet()) {
            String path = file.getKey();
            if (!safePath(path) || file.getValue().length > limit || !path.endsWith(".json")) continue;
            try {
                compiler.accept(path, file.getValue());
            } catch (RuntimeException malformed) {
                // A malformed unrelated file must not prevent other controls from loading.
            }
        }
    }
}
