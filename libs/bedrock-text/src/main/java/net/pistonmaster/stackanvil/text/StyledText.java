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

package net.pistonmaster.stackanvil.text;

import java.util.List;
import java.util.ArrayList;

public final class StyledText {

    private StyledText() {
    }

    @FunctionalInterface
    public interface Measure {
        float width(String value);
    }

    public record Formatted(String text, int[] colors) {
        public static Formatted plain(final String text) { return new Formatted(text, new int[text.length()]); }

        public Formatted sub(final int start, final int end) {
            final int[] slice = new int[end - start];
            System.arraycopy(this.colors, start, slice, 0, slice.length);
            return new Formatted(this.text.substring(start, end), slice);
        }
    }

    public static Formatted format(final String raw) {
        final StringBuilder text = new StringBuilder();
        final List<Integer> colors = new ArrayList<>();
        int color = 0;
        for (int index = 0; index < raw.length(); index++) {
            final char c = raw.charAt(index);
            if (c == '§' && index + 1 < raw.length()) {
                final char code = Character.toLowerCase(raw.charAt(++index));
                if (code == 'r') color = 0;
                else {
                    final int mapped = palette(code);
                    if (mapped != 0) color = mapped;
                }
                continue;
            }
            text.append(c);
            colors.add(color);
        }
        return new Formatted(text.toString(), colors.stream().mapToInt(Integer::intValue).toArray());
    }

    private static int palette(final char code) {
        final int rgb = switch (code) {
            case '0' -> 0x000000; case '1' -> 0x5245FF; case '2' -> 0x00AA00; case '3' -> 0x00AAAA;
            case '4' -> 0xD00000; case '5' -> 0xB50BB5; case '6' -> 0xFFAA00; case '7' -> 0xAAAAAA;
            case '8' -> 0x666666; case '9' -> 0x447FFF; case 'a' -> 0x55FF55; case 'b' -> 0x55FFFF;
            case 'c' -> 0xFF5555; case 'd' -> 0xFF55FF; case 'e' -> 0xFFFF55; case 'f' -> 0xFFFFFF;
            case 'g' -> 0xDDD605; case 'h' -> 0xD9CCB8; case 'i' -> 0xAAB4B7; case 'j' -> 0x7C5F6A;
            case 'm' -> 0xE1151F; case 'n' -> 0xC87363; case 'p' -> 0xFFBF1E; case 'q' -> 0x14A045;
            case 's' -> 0x5FECFF; case 't' -> 0x577BFF; case 'u' -> 0xB66CDD; case 'v' -> 0xFF6A00;
            default -> -1;
        };
        return rgb < 0 ? 0 : 0xFF000000 | rgb;
    }

    public static List<Formatted> wrap(final Measure measure, final Formatted text, final float width) {
        final List<Formatted> lines = new ArrayList<>();
        final String value = text.text();
        int start = 0;
        while (start <= value.length()) {
            final int newline = value.indexOf('\n', start);
            final int end = newline < 0 ? value.length() : newline;
            wrapParagraph(measure, text, start, end, width, lines);
            if (newline < 0) break;
            start = newline + 1;
        }
        return lines;
    }

    private static void wrapParagraph(final Measure measure, final Formatted text, final int start, final int end, final float width,
                               final List<Formatted> lines) {
        final String value = text.text();
        int lineStart = start;
        while (true) {
            if (measure.width(value.substring(lineStart, end)) <= width || lineStart >= end) {
                lines.add(text.sub(lineStart, end));
                return;
            }
            int cut = -1;
            for (int index = end; index > lineStart; index--) {
                if (value.charAt(index - 1) == ' ' && measure.width(value.substring(lineStart, index - 1)) <= width) {
                    cut = index - 1;
                    break;
                }
            }
            if (cut <= lineStart) {
                // break-word: the longest prefix that fits, at least one character.
                cut = value.offsetByCodePoints(lineStart, 1);
                while (cut < end) {
                    final int next = value.offsetByCodePoints(cut, 1);
                    if (measure.width(value.substring(lineStart, next)) > width) break;
                    cut = next;
                }
                lines.add(text.sub(lineStart, cut));
                lineStart = cut;
            } else {
                lines.add(text.sub(lineStart, cut));
                // A space that starts a color span stays at the start of the next line, as native draws " codes.".
                lineStart = cut > start && text.colors()[cut] != text.colors()[cut - 1] ? cut : cut + 1;
            }
        }
    }

    public static String ellipsize(final Measure measure, final String text, final float width) {
        if (measure.width(text) <= width) return text;
        for (int end = text.length(); end > 0;) {
            end = text.offsetByCodePoints(end, -1);
            final String candidate = text.substring(0, end) + "…";
            if (measure.width(candidate) <= width) return candidate;
        }
        return "…";
    }
}
