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

package net.pistonmaster.stackanvil.jsonui;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Authored dimension coefficients, resolved against the current layout after animation sampling. */
public record NativeUiDimension(List<Term> terms, int units, Unit leadingUnit) {
    private static final Pattern EXPRESSION = Pattern.compile("([+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))(%sm|%cm|%c|%x|%y|%|px)?");

    private static final int MAX_PARSED = 4096;
    private static final Map<String, NativeUiDimension> PARSED = new ConcurrentHashMap<>();

    /**
     * Layout asks every node which units its dimensions use several times per pass, so the unit set and the
     * leading unit are computed once here instead of scanning the terms on each query.
     */
    public NativeUiDimension(final List<Term> terms) {
        this(List.copyOf(terms), units(terms), leading(terms));
    }

    private static int units(final List<Term> terms) {
        int units = 0;
        for (final var term : terms) units |= 1 << term.unit.ordinal();
        return units;
    }

    private static Unit leading(final List<Term> terms) {
        for (final var term : terms) if (term.amount != 0) return term.unit;
        return null;
    }

    public static NativeUiDimension parse(final JsonElement value) {
        if (!value.isJsonPrimitive()) throw new IllegalArgumentException("Unsupported native UI dimension");
        // Layout reads the same authored values on every pass. A parsed dimension is immutable, so it is shared;
        // invalid expressions are not cached and fail again on each read. Gson keeps authored numbers as text and
        // parses them on each read, so numbers are cached under their text too, apart from expression strings.
        final boolean number = value.getAsJsonPrimitive().isNumber();
        final String text = number ? "#" + value.getAsNumber() : value.getAsString();
        final NativeUiDimension cached = PARSED.get(text);
        if (cached != null) return cached;
        final NativeUiDimension parsed = number
            ? new NativeUiDimension(List.of(new Term(Unit.PIXELS, finite(value.getAsFloat()))))
            : parse(text);
        if (PARSED.size() >= MAX_PARSED) PARSED.clear();
        PARSED.put(text, parsed);
        return parsed;
    }

    private static NativeUiDimension parse(final String text) {
        final String expression = text.replace(" ", "");
        if (expression.equals("default")) return new NativeUiDimension(List.of(new Term(Unit.DEFAULT, 1)));
        if (expression.equals("fill")) return new NativeUiDimension(List.of(new Term(Unit.FILL, 1)));
        final var matcher = EXPRESSION.matcher(expression);
        final var terms = new ArrayList<Term>();
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() != end || end != 0 && expression.charAt(end) != '+' && expression.charAt(end) != '-')
                throw new IllegalArgumentException("Unsupported native UI dimension expression");
            final String unit = matcher.group(2);
            terms.add(new Term(switch (unit == null ? "px" : unit) {
                case "%" -> Unit.PARENT;
                case "%c" -> Unit.CHILDREN;
                case "%cm" -> Unit.MAX_CHILD;
                case "%x" -> Unit.WIDTH;
                case "%y" -> Unit.HEIGHT;
                case "%sm" -> Unit.SIBLING;
                default -> Unit.PIXELS;
            }, finite(Float.parseFloat(matcher.group(1)))));
            end = matcher.end();
        }
        if (end == 0 || end != expression.length()) throw new IllegalArgumentException("Unsupported native UI dimension expression");
        return new NativeUiDimension(List.copyOf(terms));
    }

    public boolean uses(final Unit unit) { return (this.units & 1 << unit.ordinal()) != 0; }

    /** Native builds no dependency term for a zero coefficient, so a bound made only of zeros is absent. */
    public boolean hasTerms() { return this.leadingUnit != null; }

    /** The unit of the first term that native keeps, or null when every coefficient is zero. */
    @Override
    public Unit leadingUnit() { return this.leadingUnit; }

    /**
     * Sums the terms, skipping zero coefficients as native does. An unsolved (NaN) input yields NaN only when a
     * term depends on it, and an overflow stays infinite so the layout can apply its native range.
     */
    public float resolve(final float parent, final float content, final float maximum, final float width,
                  final float height, final float sibling, final float fallback) {
        float result = 0;
        for (final var term : this.terms) if (term.amount != 0) result += term.amount * switch (term.unit) {
            case PIXELS -> 1;
            case PARENT -> parent / 100;
            case CHILDREN -> content / 100;
            case MAX_CHILD -> maximum / 100;
            case WIDTH -> width / 100;
            case HEIGHT -> height / 100;
            case SIBLING -> sibling / 100;
            case DEFAULT -> fallback;
            case FILL -> Math.max(0, parent);
        };
        return result;
    }

    public NativeUiDimension interpolate(final NativeUiDimension to, final float factor) {
        final var fromTerms = coefficients(this);
        final var toTerms = coefficients(to);
        final var result = new ArrayList<Term>();
        // Native constructors merge the endpoint bases, inserting zero coefficients for missing units.
        for (final var unit : Unit.values()) if (fromTerms.containsKey(unit) || toTerms.containsKey(unit)) {
            final float from = fromTerms.getOrDefault(unit, 0F);
            final float end = toTerms.getOrDefault(unit, 0F);
            result.add(new Term(unit, finite(from + (end - from) * factor)));
        }
        return new NativeUiDimension(List.copyOf(result));
    }

    private static EnumMap<Unit, Float> coefficients(final NativeUiDimension dimension) {
        final var result = new EnumMap<Unit, Float>(Unit.class);
        for (final var term : dimension.terms) result.merge(term.unit, term.amount, Float::sum);
        return result;
    }

    private static float finite(final float value) {
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite native UI dimension");
        return value;
    }

    public enum Unit { PIXELS, PARENT, CHILDREN, MAX_CHILD, WIDTH, HEIGHT, SIBLING, DEFAULT, FILL }
    public record Term(Unit unit, float amount) {}
}
