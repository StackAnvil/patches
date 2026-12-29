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

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Split input placeholders without flattening the surrounding styled text. */
public final class InputKeys {
    private static final Pattern INPUT_KEY = Pattern.compile(":_input_key\\.(inventory|forward|back|left|right|jump|sneak|sprint|attack|use|chat):");

    private InputKeys() {}

    public record Part(String text, boolean key) {}

    public static List<Part> split(final String text) {
        final var matcher = INPUT_KEY.matcher(text);
        if (!matcher.find()) return List.of(new Part(text, false));
        final List<Part> parts = new ArrayList<>();
        parts.add(new Part(text.substring(0, matcher.start()), false));
        int end = matcher.start();
        do {
            if (end < matcher.start()) parts.add(new Part(text.substring(end, matcher.start()), false));
            parts.add(new Part("key." + matcher.group(1), true));
            end = matcher.end();
        } while (matcher.find());
        if (end < text.length()) parts.add(new Part(text.substring(end), false));
        return List.copyOf(parts);
    }
}
