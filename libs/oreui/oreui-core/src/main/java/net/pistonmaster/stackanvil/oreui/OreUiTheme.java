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

package net.pistonmaster.stackanvil.oreui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CSS custom properties of the versioned OreUI theme stylesheets. Gameplay pages load the menus theme, then the
 * gameplay theme. Custom properties inherit, so a data-driven form sees the {@code .gameplay} root values, then the
 * {@code .menus} wrapper around the route, then its panel's color mode class from both sheets in load order.
 */
public final class OreUiTheme {
    /** One OreUI rem is five Java GUI pixels: a 4-texel container border is 0.8rem, and body text is 1.8rem. */
    public static final float GUI_PIXELS_PER_REM = 5F;
    private final Map<String, Map<String, String>> rules;

    OreUiTheme(final List<String> stylesheets) {
        final Map<String, Map<String, String>> rules = new HashMap<>();
        for (final String stylesheet : stylesheets) parse(stylesheet, rules);
        this.rules = rules;
    }

    public static OreUiTheme of(final String... stylesheets) { return new OreUiTheme(List.of(stylesheets)); }

    /**
     * The resolved properties for nested mode classes, outermost first, such as a panel {@code colorMode} and then a
     * text {@code styleId}. Empty modes keep the wrapper values. Pack-defined {@code ddui-style-id} classes come from
     * pack stylesheets that are not bundled, so a mode containing {@code :} adds nothing.
     */
    public Values values(final String... modes) {
        final Map<String, String> values = new LinkedHashMap<>();
        this.merge(values, ".gameplay");
        this.merge(values, ".menus");
        for (final String mode : modes) {
            if (mode == null || !mode.trim().matches("[A-Za-z0-9_-]+")) continue;
            this.merge(values, ".menus ." + mode.trim());
            this.merge(values, ".gameplay ." + mode.trim());
        }
        return new Values(values);
    }

    private void merge(final Map<String, String> values, final String selector) {
        final var rule = this.rules.get(selector);
        if (rule != null) values.putAll(rule);
    }

    /** Collects custom properties from plain rules. At-rules such as keyframes are skipped with their nested blocks. */
    static void parse(final String css, final Map<String, Map<String, String>> rules) {
        int index = 0;
        final int length = css.length();
        while (index < length) {
            final int open = css.indexOf('{', index);
            if (open < 0) break;
            final String selectors = stripComments(css.substring(index, open)).trim();
            if (selectors.startsWith("@") || selectors.contains("}")) {
                index = skipBlock(css, open);
                continue;
            }
            final int close = css.indexOf('}', open);
            if (close < 0) break;
            final String body = css.substring(open + 1, close);
            final Map<String, String> declarations = new LinkedHashMap<>();
            for (final String declaration : split(body)) {
                final int colon = declaration.indexOf(':');
                if (colon < 0) continue;
                final String name = declaration.substring(0, colon).trim();
                if (name.startsWith("--")) declarations.put(name.substring(2), declaration.substring(colon + 1).trim());
            }
            if (!declarations.isEmpty()) for (final String selector : selectors.split(",")) {
                rules.computeIfAbsent(selector.trim().replaceAll("\\s+", " "), _ -> new LinkedHashMap<>()).putAll(declarations);
            }
            index = close + 1;
        }
    }

    private static List<String> split(final String body) {
        final List<String> parts = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < body.length(); i++) {
            final char c = body.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth = Math.max(0, depth - 1);
            else if (c == ';' && depth == 0) { parts.add(body.substring(start, i)); start = i + 1; }
        }
        parts.add(body.substring(start));
        return parts;
    }

    private static int skipBlock(final String css, final int open) {
        int depth = 0;
        for (int i = open; i < css.length(); i++) {
            final char c = css.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i + 1;
        }
        return css.length();
    }

    private static String stripComments(final String text) { return text.replaceAll("(?s)/\\*.*?\\*/", ""); }

    /** Resolved custom properties with {@code var()} references expanded on read. */
    public static final class Values {
        private final Map<String, String> values;

        Values(final Map<String, String> values) { this.values = values; }

        public String raw(final String name) { return this.resolve(this.values.get(name), 0); }

        private String resolve(final String value, final int depth) {
            if (value == null || depth > 16 || !value.contains("var(")) return value;
            final var matcher = Pattern.compile("var\\(--([A-Za-z0-9_-]+)(?:,([^)]*))?\\)").matcher(value);
            final StringBuilder out = new StringBuilder();
            while (matcher.find()) {
                String replacement = this.values.get(matcher.group(1));
                if (replacement == null) replacement = matcher.group(2) == null ? "" : matcher.group(2).trim();
                matcher.appendReplacement(out, Matcher.quoteReplacement(this.resolve(replacement, depth + 1)));
            }
            matcher.appendTail(out);
            return out.toString();
        }

        /** A length in GUI pixels. Supports rem, px (OreUI's root font is 10px, so two px per GUI pixel) and unitless zero. */
        public float length(final String name, final float fallback) { return parseLength(this.raw(name), fallback); }

        /** Four lengths in CSS shorthand order: top, right, bottom, left. */
        public float[] lengths(final String name) {
            final String value = this.raw(name);
            if (value == null) return new float[4];
            final String[] parts = value.trim().split("\\s+");
            final float[] out = new float[4];
            for (int i = 0; i < 4; i++) {
                final String part = parts[switch (parts.length) {
                    case 1 -> 0;
                    case 2 -> i % 2;
                    case 3 -> i == 3 ? 1 : i;
                    default -> Math.min(i, parts.length - 1);
                }];
                out[i] = parseLength(part, 0);
            }
            return out;
        }

        /** An ARGB color, or the fallback when absent or not a plain color. */
        public int color(final String name, final int fallback) { return parseColor(this.raw(name), fallback); }

        /** The bundle path of a {@code url(/hbui/assets/...)} value, or null. */
        public String image(final String name) {
            final String value = this.raw(name);
            if (value == null) return null;
            final var matcher = Pattern.compile("url\\(\"?/?(hbui/assets/[^\")]+)\"?\\)").matcher(value);
            return matcher.find() ? matcher.group(1) : null;
        }

        /** The border-image slice in texels, top, right, bottom, left. */
        public int[] slice(final String name) {
            final String value = this.raw(name);
            final int[] out = new int[4];
            if (value == null) return out;
            final String[] parts = value.replace("fill", "").trim().split("\\s+");
            for (int i = 0; i < 4 && parts.length > 0; i++) {
                final String part = parts[switch (parts.length) {
                    case 1 -> 0;
                    case 2 -> i % 2;
                    case 3 -> i == 3 ? 1 : i;
                    default -> Math.min(i, parts.length - 1);
                }];
                try { out[i] = Math.round(Float.parseFloat(part)); }
                catch (final NumberFormatException ignored) { out[i] = 0; }
            }
            return out;
        }
    }

    static float parseLength(final String value, final float fallback) {
        if (value == null) return fallback;
        final String trimmed = value.trim().toLowerCase(Locale.ROOT);
        try {
            if (trimmed.endsWith("rem")) return Float.parseFloat(trimmed.substring(0, trimmed.length() - 3)) * GUI_PIXELS_PER_REM;
            if (trimmed.endsWith("px")) return Float.parseFloat(trimmed.substring(0, trimmed.length() - 2)) * GUI_PIXELS_PER_REM / 10F;
            final float number = Float.parseFloat(trimmed);
            return number == 0 ? 0 : fallback;
        } catch (final NumberFormatException invalid) {
            return fallback;
        }
    }

    public static int parseColor(final String value, final int fallback) {
        if (value == null) return fallback;
        final String trimmed = value.trim().toLowerCase(Locale.ROOT);
        if (trimmed.equals("transparent")) return 0;
        try {
            if (trimmed.startsWith("#")) {
                final String hex = trimmed.substring(1);
                return switch (hex.length()) {
                    case 3 -> 0xFF000000 | Integer.parseInt("" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1)
                        + hex.charAt(2) + hex.charAt(2), 16);
                    case 6 -> 0xFF000000 | Integer.parseInt(hex, 16);
                    case 8 -> Integer.parseUnsignedInt(hex.substring(6) + hex.substring(0, 6), 16);
                    default -> fallback;
                };
            }
            if (trimmed.startsWith("rgb")) {
                final String[] parts = trimmed.substring(trimmed.indexOf('(') + 1, trimmed.lastIndexOf(')')).split(",");
                final int r = Integer.parseInt(parts[0].trim()), g = Integer.parseInt(parts[1].trim()), b = Integer.parseInt(parts[2].trim());
                final float a = parts.length > 3 ? Float.parseFloat(parts[3].trim()) : 1F;
                return Math.round(Math.clamp(a, 0F, 1F) * 255F) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
            }
        } catch (final RuntimeException invalid) {
            return fallback;
        }
        return fallback;
    }
}
