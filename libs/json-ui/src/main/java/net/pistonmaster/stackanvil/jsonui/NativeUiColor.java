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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

/** Image-component RGBA, kept unclamped during native animation interpolation. */
public record NativeUiColor(float red, float green, float blue, float alpha) {
    public static final NativeUiColor WHITE = new NativeUiColor(1, 1, 1, 1);

    public static NativeUiColor parse(final JsonElement value) {
        if (value == null || value.isJsonNull()) return WHITE;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            return switch (value.getAsString()) {
                case "red" -> new NativeUiColor(1, 0, 0, 1);
                case "green" -> new NativeUiColor(0, 1, 0, 1);
                case "blue" -> new NativeUiColor(0, 0, 1, 1);
                case "purple" -> new NativeUiColor(1, 0, 1, 1);
                case "cyan" -> new NativeUiColor(0, 1, 1, 1);
                case "nil" -> new NativeUiColor(0, 0, 0, 0);
                case "black" -> new NativeUiColor(0, 0, 0, 1);
                case "yellow" -> new NativeUiColor(1, 1, 0, 1);
                case "orange" -> new NativeUiColor(.85F, .5F, .2F, 1);
                case "grey", "gray" -> new NativeUiColor(.5F, .5F, .5F, 1);
                default -> WHITE;
            };
        }
        if (!value.isJsonArray()) return WHITE;
        final var channels = value.getAsJsonArray();
        return new NativeUiColor(channel(channels, 0), channel(channels, 1), channel(channels, 2), channel(channels, 3));
    }

    private static float channel(final JsonArray values, final int index) {
        if (index >= values.size() || values.get(index).isJsonNull()) return 1;
        final float channel = values.get(index).getAsFloat();
        if (!Float.isFinite(channel)) throw new IllegalArgumentException("Non-finite native UI color");
        return channel;
    }

    public NativeUiColor interpolate(final NativeUiColor to, final float factor) {
        return new NativeUiColor(this.red + (to.red - this.red) * factor,
            this.green + (to.green - this.green) * factor, this.blue + (to.blue - this.blue) * factor,
            this.alpha + (to.alpha - this.alpha) * factor);
    }

    public int argb(final float opacity) {
        return byteChannel(this.alpha * opacity) << 24 | byteChannel(this.red) << 16
            | byteChannel(this.green) << 8 | byteChannel(this.blue);
    }

    private static int byteChannel(final float value) { return Math.round(Math.clamp(value, 0, 1) * 255); }
}
