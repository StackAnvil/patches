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

/** Applies the native label size multiplier to the selected font's metrics and drawing. */
public final class NativeUiFont {
    private NativeUiFont() {}

    public static float scale(final UiScene.Node node) {
        final float multiplier = switch (node.string("font_size", "normal")) {
            case "small" -> .5F;
            case "large" -> 2F;
            case "extra_large" -> 4F;
            default -> 1F;
        };
        final float scale = multiplier * node.number("font_scale_factor", 1);
        if (!Float.isFinite(scale) || scale < 0) throw new IllegalArgumentException("Unsupported native UI font scale");
        return scale;
    }

    /** Snap the label origin in physical pixels before applying its font-size transform. */
    public static Origin origin(final float x, final float y, final float fontScale, final int uiScale) {
        return new Origin(snap(x, fontScale, uiScale), snap(y + 1, fontScale, uiScale));
    }

    public static Origin origin(final UiScene.Node node, final float x, final float y,
                                final float fontScale, final int uiScale) {
        final float displayScale = node.number("font_origin_scale", 1);
        if (!Float.isFinite(displayScale) || displayScale <= 0) {
            throw new IllegalArgumentException("Unsupported native font origin scale");
        }
        final float grid = fontScale * displayScale;
        if (!Float.isFinite(grid) || grid <= 0) {
            throw new IllegalArgumentException("Unsupported native font origin grid");
        }
        // Native skips the pixel snap for MSDF faces (0x146c0b7b7), so their labels keep the fractional origin.
        if (!node.flag("font_origin_snap", true)) return new Origin(x, y + 1);
        return origin(x, y, grid, uiScale);
    }

    private static float snap(final float coordinate, final float fontScale, final int uiScale) {
        // Native converts scaled float coordinates to integers before multiplying by the inverse scale.
        return (int) (coordinate * (uiScale / fontScale)) * (fontScale / uiScale);
    }

    /**
     * Offset from the box's left edge to a centered MSDF line, in GUI units. Native 1.26.60.5 ({@code 0x146c0c014-0x146c0c07f})
     * truncates half the line width to the UI pixel grid in the face's own scale, which is the font scale times
     * {@link #MSDF_FACE_SCALE}, and starts the line half a face unit left of the box center minus that half width.
     *
     * @param lineWidth the native line width, already rounded up in GUI units
     */
    public static float msdfCenterOffset(final float boxWidth, final float lineWidth, final float fontScale, final int uiScale) {
        final float face = fontScale * MSDF_FACE_SCALE;
        if (face == 0) return 0;
        return boxWidth / 2 - face / 2 - face * (int) (uiScale * lineWidth / (2 * face)) / uiScale;
    }

    /** The smooth face's measure factor ({@code 0x140e6be40} receives 4/3 times the font scale). */
    static final float MSDF_FACE_SCALE = 4F / 3F;

    public record Origin(float x, float y) { }

    public static int wrapWidth(final UiScene.Node node, final float width) {
        final float scale = scale(node);
        return scale == 0 ? Integer.MAX_VALUE : Math.max(1, (int) (width / scale));
    }

    public static float lineHeight(final UiScene.Node node) {
        final float height = node.number("font_line_height", 10);
        if (!Float.isFinite(height) || height <= 0 || height > 4096) {
            throw new IllegalArgumentException("Unsupported native UI font line height");
        }
        return height;
    }

    /** Native labels admit rounded rows with a two-unit allowance on the final row. */
    public static int visibleLines(final UiScene.Node node, final float height) {
        final float scale = scale(node);
        if (scale == 0 || height < 0) return 0;
        // Retain precision at the preceding float: float addition can round it onto the boundary.
        return Math.max(0, (int) Math.floor(((double) height / scale + 2) / Math.ceil(lineHeight(node))));
    }

    /**
     * The width of one line in label units. Native 1.26.60.5 sums the glyph advances, multiplies by the font scale and
     * rounds up in screen units ({@code ceilf} in {@code 0x140e6be40-0x140e6c126}), so the width is whole only after
     * scaling.
     */
    public static float lineWidth(final float advances, final float scale) {
        if (scale == 0) return 0;
        return (float) Math.ceil(advances * scale) / scale;
    }

    public static NativeUiLayout.Size intrinsic(final UiScene.Node node, final float width,
                                             final int lines) {
        final float scale = scale(node);
        return new NativeUiLayout.Size(width * scale, lines * lineHeight(node) * scale);
    }

    public static NativeUiLayout.Size constrained(final UiScene.Node node, final float width,
                                               final int lines) {
        return new NativeUiLayout.Size(width, lines * lineHeight(node) * scale(node));
    }
}
