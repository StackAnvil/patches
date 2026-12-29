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
package net.pistonmaster.stackanvil.text;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class RawText {

    private RawText() {
    }

    /** Return the original input if a resource contains plain text or malformed JSON. */
    public static String resolve(final String value, final Function<String, String> translator) {
        return resolveWith(value, json -> render(JsonParser.parseString(json), translator, 0));
    }

    public static String resolveWith(final String value, final Function<String, String> renderer) {
        if (!value.stripLeading().startsWith("{")) return value;
        try {
            final var root = JsonParser.parseString(value).getAsJsonObject();
            if (!root.has("rawtext")) return value;
            return renderer.apply(value);
        } catch (RuntimeException malformed) {
            return value;
        }
    }

    private static String render(final JsonElement part, final Function<String, String> translator, final int depth) {
        if (depth > 64) throw new IllegalArgumentException("Too many nested translations");
        if (part.isJsonPrimitive()) return part.getAsString();
        final var node = part.getAsJsonObject();
        if (node.has("rawtext")) {
            final var text = new StringBuilder();
            for (final var child : node.getAsJsonArray("rawtext")) text.append(render(child, translator, depth + 1));
            return text.toString();
        }
        if (node.has("text")) return node.get("text").getAsString();
        final String key = node.get("translate").getAsString();
        final String translated = translator.apply(key);
        final var args = new ArrayList<String>();
        if (node.has("with")) {
            final var with = node.get("with");
            final var values = with.isJsonArray() ? with.getAsJsonArray() : with.getAsJsonObject().getAsJsonArray("rawtext");
            for (final var child : values) args.add(render(child, translator, depth + 1));
        }
        return substitute(translated == null ? key : translated, args);
    }

    public static String substitute(final String pattern, final List<String> arguments) {
        final var out = new StringBuilder();
        int sequential = 0;
        for (int i = 0; i < pattern.length(); i++) {
            final char c = pattern.charAt(i);
            if (c != '%' || i + 1 == pattern.length()) {
                out.append(c);
                continue;
            }
            final char next = pattern.charAt(i + 1);
            final int index = next == 's' ? sequential++ : next >= '1' && next <= '9' ? next - '1' : -1;
            if (index >= 0 && index < arguments.size()) {
                out.append(arguments.get(index));
                i++;
            } else {
                out.append(c);
                if (next == '%') i++;
            }
        }
        return out.toString();
    }
}
