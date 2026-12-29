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
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

public final class FontRasterizer {
    private static final int MSDF_GRID = 16;
    private static final int MSDF_CELL = 64;
    private static final int COVERAGE_CELL = 32;
    private static final int COVERAGE_SAMPLES = 4;
    private static final int MSDF_NATIVE_EDGE = 74;

    private FontRasterizer() { }

    public static byte[] rasterizeMsdfPage(final byte[] png) {
        final BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(png));
        } catch (final IOException | RuntimeException e) {
            return null;
        }
        if (source == null || source.getWidth() != MSDF_GRID * MSDF_CELL || source.getHeight() != MSDF_GRID * MSDF_CELL) {
            return null;
        }
        final int width = source.getWidth();
        final int[] argb = source.getRGB(0, 0, width, source.getHeight(), null, 0, width);
        final int size = MSDF_GRID * COVERAGE_CELL;
        final double scale = (double) width / size;
        final BufferedImage output = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int inside = 0;
                for (int sy = 0; sy < COVERAGE_SAMPLES; sy++) {
                    for (int sx = 0; sx < COVERAGE_SAMPLES; sx++) {
                        final double u = (x + (sx + .5) / COVERAGE_SAMPLES) * scale - .5;
                        final double v = (y + (sy + .5) / COVERAGE_SAMPLES) * scale - .5;
                        final double r = bilinear(argb, width, u, v, 16);
                        final double g = bilinear(argb, width, u, v, 8);
                        final double b = bilinear(argb, width, u, v, 0);
                        if (Math.max(Math.min(r, g), Math.min(Math.max(r, g), b)) >= MSDF_NATIVE_EDGE) {
                            inside++;
                        }
                    }
                }
                output.setRGB(x, y, (int) Math.round(inside * 255D / (COVERAGE_SAMPLES * COVERAGE_SAMPLES)) << 24 | 0xFFFFFF);
            }
        }
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(output, "png", bytes);
        } catch (final IOException e) {
            return null;
        }
        return bytes.toByteArray();
    }

    private static double bilinear(final int[] argb, final int width, final double u, final double v, final int shift) {
        final int height = argb.length / width;
        final int x0 = Math.min(Math.max((int) Math.floor(u), 0), width - 1);
        final int y0 = Math.min(Math.max((int) Math.floor(v), 0), height - 1);
        final int x1 = Math.min(x0 + 1, width - 1);
        final int y1 = Math.min(y0 + 1, height - 1);
        final double fx = Math.min(Math.max(u - x0, 0), 1);
        final double fy = Math.min(Math.max(v - y0, 0), 1);
        final double top = (argb[y0 * width + x0] >> shift & 0xFF) * (1 - fx) + (argb[y0 * width + x1] >> shift & 0xFF) * fx;
        final double bottom = (argb[y1 * width + x0] >> shift & 0xFF) * (1 - fx) + (argb[y1 * width + x1] >> shift & 0xFF) * fx;
        return top * (1 - fy) + bottom * fy;
    }

}
