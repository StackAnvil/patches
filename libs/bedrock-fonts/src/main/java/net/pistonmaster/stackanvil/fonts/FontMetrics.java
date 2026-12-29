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
package net.pistonmaster.stackanvil.fonts;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

public final class FontMetrics {
    public static final double TTF_DISPLAY_SCALE = 1.5D;

    private FontMetrics() { }

    public record Metrics(double size, double baseline, double lineHeight) { }

    public static Metrics metrics(final byte[] bytes, final int renderHeight) {
        if (renderHeight <= 0 || renderHeight >= 256 || bytes == null || bytes.length < 12) {
            return null;
        }
        try {
            final ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
            if (buffer.getInt(0) != 0x00010000) {
                return null;
            }
            final int count = Short.toUnsignedInt(buffer.getShort(4));
            if (count > 256 || 12L + count * 16L > bytes.length) {
                return null;
            }
            int units = 0;
            int ascent = 0;
            int descent = 0;
            int gap = 0;
            for (int index = 0; index < count; index++) {
                final int record = 12 + index * 16;
                final int tag = buffer.getInt(record);
                final long offset = Integer.toUnsignedLong(buffer.getInt(record + 8));
                final long length = Integer.toUnsignedLong(buffer.getInt(record + 12));
                if (offset + length > bytes.length) {
                    return null;
                }
                if (tag == 0x68656164 && length >= 20) {
                    units = Short.toUnsignedInt(buffer.getShort((int) offset + 18));
                } else if (tag == 0x68686561 && length >= 8) {
                    ascent = buffer.getShort((int) offset + 4);
                    descent = buffer.getShort((int) offset + 6);
                    if (length >= 10) {
                        gap = buffer.getShort((int) offset + 8);
                    }
                }
            }
            if (units < 16 || ascent <= descent || ascent - descent > 65535) {
                return null;
            }
            final float scale = (float) renderHeight / (ascent - descent);
            final double size = 8D * units / (ascent - descent);
            final double baseline = 8D + (int) (descent * scale) * 8D / renderHeight;
            final double lineHeight = ((int) (ascent * scale) - (int) (descent * scale) + (int) (gap * scale)) * 8D / renderHeight * TTF_DISPLAY_SCALE;
            return lineHeight > 0 && lineHeight <= 4096 ? new Metrics(size * TTF_DISPLAY_SCALE, baseline * TTF_DISPLAY_SCALE, lineHeight) : null;
        } catch (final IndexOutOfBoundsException ignored) {
            return null;
        }
    }

    /** Append the first advance found for each nonzero glyph in a sixteen-column atlas. */
    public static void measure(short[] advances, BufferedImage image, List<String> rows, int height) {
        final int cellWidth = image.getWidth() / 16;
        final int cellHeight = image.getHeight() / rows.size();
        for (int row = 0; row < rows.size(); row++) {
            final String glyphs = rows.get(row);
            for (int column = 0; column < 16; column++) {
                final char glyph = glyphs.charAt(column);
                if (glyph == 0 || advances[glyph] != 0) continue;
                int width = cellWidth;
                search:
                for (; width > 0; width--) {
                    for (int y = 0; y < cellHeight; y++) {
                        if (image.getRGB(column * cellWidth + width - 1, row * cellHeight + y) >>> 24 != 0) break search;
                    }
                }
                advances[glyph] = (short) (Math.round((float) width * height / cellHeight) + 1);
            }
        }
    }
}
