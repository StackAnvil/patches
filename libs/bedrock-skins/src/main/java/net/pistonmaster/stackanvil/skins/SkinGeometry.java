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

package net.pistonmaster.stackanvil.skins;

import java.awt.image.BufferedImage;

/** Convert a strip's texture dimensions and mesh UVs to the coordinates of one animation frame. */
public record SkinGeometry(int width, int height, int frameWidth, int frameHeight) {
    public static SkinGeometry layout(final BufferedImage image, final int width, final int height,
                                      final float declaredFrames, final int type) {
        final int frames = (int) declaredFrames;
        if (image == null
                || frames < 1
                || frames > 256
                || frames != declaredFrames
                || width < 1
                || height < 1) {
            throw new IllegalArgumentException("Invalid animated geometry texture");
        }
        if (frames == 1 || image.getWidth() != width || image.getHeight() != height) {
            return new SkinGeometry(width, height, width, height);
        }
        final int nominalSize = type == 3 ? 128 : 32;
        final boolean horizontal = height == nominalSize && width == nominalSize * frames;
        final int frameWidth = horizontal ? width / frames : width;
        final int frameHeight = horizontal ? height : height / frames;
        if ((!horizontal && height % frames != 0) || frameHeight < 1) {
            throw new IllegalArgumentException("Animation strip does not contain complete frames");
        }
        return new SkinGeometry(width, height, frameWidth, frameHeight);
    }

    public float u(final float u) {
        return u * this.width / this.frameWidth;
    }

    public float v(final float v, final boolean normalized) {
        return normalized ? 1F - (1F - v) * this.height / this.frameHeight : v - this.height + this.frameHeight;
    }
}
