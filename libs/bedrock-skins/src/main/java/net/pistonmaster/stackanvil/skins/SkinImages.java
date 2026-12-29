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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Arrays;
import java.util.Objects;

public final class SkinImages {

    private SkinImages() { }

    public static BufferedImage javaHeadTexture(final BufferedImage source) {
        final int width = source.getWidth();
        final int height = source.getHeight();
        if (width != height * 2) return source;
        final BufferedImage square = new BufferedImage(width, width, BufferedImage.TYPE_INT_ARGB);
        square.setRGB(0, 0, width, height, source.getRGB(0, 0, width, height, null, 0, width), 0, width);
        return square;
    }

    /** Converts pixels to NativeImage ABGR order with one bulk sRGB read, the same values as per-pixel getRGB. */
    public static int[] abgrPixels(final BufferedImage image) {
        final int width = image.getWidth();
        final int[] pixels = readPixels(image, 0, image.getHeight(), null);
        for (int index = 0; index < pixels.length; index++) {
            final int argb = pixels[index];
            pixels[index] = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF);
        }
        return pixels;
    }

    /**
     * Whether two skin transports carry the same appearance. Images compare by their sRGB pixels, since every
     * received transport decodes new image objects; every other record component compares by value.
     */
    public static boolean sameSkin(final Object first, final Object second) {
        if (first == second) return true;
        if (first == null || second == null || first.getClass() != second.getClass()) return false;
        if (first instanceof BufferedImage image) return samePixels(image, (BufferedImage) second);
        if (first instanceof List<?> list) {
            final List<?> other = (List<?>) second;
            if (list.size() != other.size()) return false;
            for (int index = 0; index < list.size(); index++) if (!sameSkin(list.get(index), other.get(index))) return false;
            return true;
        }
        if (first instanceof Record) {
            for (final RecordComponent component : first.getClass().getRecordComponents()) {
                try {
                    if (!sameSkin(component.getAccessor().invoke(first), component.getAccessor().invoke(second))) return false;
                } catch (final IllegalAccessException | InvocationTargetException e) {
                    return false;
                }
            }
            return true;
        }
        return Objects.equals(first, second);
    }

    private static int[] readPixels(final BufferedImage image, final int y, final int height, final int[] target) {
        // Bedrock decodes straight ARGB. Raster reads also respect subimage offsets and scanline strides.
        if (image.getType() == BufferedImage.TYPE_INT_ARGB)
            return (int[]) image.getRaster().getDataElements(0, y, image.getWidth(), height, target);
        return image.getRGB(0, y, image.getWidth(), height, target, 0, image.getWidth());
    }

    private static boolean samePixels(final BufferedImage first, final BufferedImage second) {
        if (first.getWidth() != second.getWidth() || first.getHeight() != second.getHeight()) return false;
        final int width = first.getWidth();
        final int[] firstRow = new int[width], secondRow = new int[width];
        for (int y = 0; y < first.getHeight(); y++) {
            readPixels(first, y, 1, firstRow);
            readPixels(second, y, 1, secondRow);
            if (!Arrays.equals(firstRow, secondRow)) return false;
        }
        return true;
    }
}
