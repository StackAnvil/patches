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

/** Physical OreUI bounds before transforms. Snapping applies to a resolved box, before cached text offsets. */
public record OreUiBox(float x, float y, float width, float height) {
    public OreUiBox {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(width) || !Float.isFinite(height))
            throw new IllegalArgumentException("Invalid OreUI box");
    }

    /** The caller resolves the node's native rendering option. Insets stay fractional until the content box is complete. */
    public OreUiBox content(final Insets border, final Insets padding, final boolean snap) {
        final var content = new OreUiBox((border.left + this.x) + padding.left,
                (border.top + this.y) + padding.top,
                this.width - (((border.left + border.right) + padding.left) + padding.right),
                this.height - (((border.top + border.bottom) + padding.top) + padding.bottom));
        return snap ? content.snapped() : content;
    }

    public OreUiBox snapped() {
        final float fractionX = this.x - truncate(this.x), fractionY = this.y - truncate(this.y);
        return new OreUiBox(round(this.x), round(this.y),
                round(fractionX + this.width) - round(fractionX),
                round(fractionY + this.height) - round(fractionY));
    }

    // Native rectangle snapping adds a signed half in float precision before cvttss2si.
    // This differs from CRT roundf and from rounding each absolute edge independently.
    private static float round(final float value) { return truncate(value + Math.copySign(.5F, value)); }

    private static int truncate(final float value) {
        return value >= 0x1p31F || value < -0x1p31F ? Integer.MIN_VALUE : (int) value;
    }

    public record Insets(float left, float right, float top, float bottom) {
        public static final Insets NONE = new Insets(0, 0, 0, 0);
    }
}
