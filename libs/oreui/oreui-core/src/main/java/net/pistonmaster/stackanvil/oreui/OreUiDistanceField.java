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

/** Native CPU distance transform for the 52-pixel OreUI glyph cache. */
public final class OreUiDistanceField {
    private OreUiDistanceField() { }
    private static final float INV_255 = Float.intBitsToFloat(0x3b808080);
    private static final float SQRT_2 = Float.intBitsToFloat(0x3fb504f3);
    private static final float EPSILON = 0.001F;

    public record Field(int width, int height, int stride, byte[] pixels) {}

    public static Field generate(byte[] source, int width, int height, int pitch) {
        if (width <= 0 || height <= 0 || width > 2048 || height > 2048 || pitch != width
                || source.length != pitch * height) {
            throw new IllegalArgumentException("Invalid OreUI distance-field source");
        }
        int sw = width + 2, sh = height + 2;
        byte[] padded = new byte[sw * sh];
        for (int y = 0; y < height; y++) {
            System.arraycopy(source, y * pitch, padded, (y + 1) * sw + 1, width);
        }
        int w = width + 10, h = height + 10;
        float[] alpha = new float[w * h], squared = new float[w * h];
        float[] dx = new float[w * h], dy = new float[w * h];
        boolean[] seed = new boolean[w * h];
        int[] nx = {-1, 1, -1, 0, 1, -1, 0, 1};
        int[] ny = {0, 0, -1, -1, -1, 1, 1, 1};
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                int a = Byte.toUnsignedInt(padded[y * sw + x]);
                int i = (y + 4) * w + x + 4;
                alpha[i] = a == 255 ? 1F : a * INV_255;
                for (int n = 0; n < 8; n++) {
                    int xx = x + nx[n], yy = y + ny[n];
                    int b = xx < 0 || xx >= sw || yy < 0 || yy >= sh ? 0
                            : Byte.toUnsignedInt(padded[yy * sw + xx]);
                    if ((a >= 128) != (b >= 128) || (a < 128 && b < 128 && a != 0 && b != 0)) {
                        seed[i] = true;
                        break;
                    }
                }
            }
        }
        for (int i = 0; i < alpha.length; i++) {
            squared[i] = 2_000_000F;
            dx[i] = dy[i] = 1000F;
            if (!seed[i]) continue;
            float gx = ((((alpha[i - w + 1] - alpha[i - w - 1]) + alpha[i + 1] * SQRT_2)
                    - alpha[i - 1] * SQRT_2) + alpha[i + w + 1]) - alpha[i + w - 1];
            float gy = ((((alpha[i + w - 1] - alpha[i - w - 1]) + alpha[i + w] * SQRT_2)
                    - alpha[i - w] * SQRT_2) + alpha[i + w + 1]) - alpha[i - w + 1];
            if (Math.abs(gx) > EPSILON || Math.abs(gy) > EPSILON) {
                float inverse = 1F / sqrt(gy * gy + gx * gx);
                gx *= inverse;
                gy *= inverse;
            }
            float distance = edgeDistance(gx, gy, alpha[i]);
            dx[i] = distance * gx;
            dy[i] = distance * gy;
            squared[i] = distance * distance;
        }
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                if (seed[i]) continue;
                int s = i - w - 1;
                float t = (dy[s] + dx[s]) - 1F;
                update(i, s, squared[s] - (t + t), -1F, -1F, squared, dx, dy);
                s = i - w;
                update(i, s, (squared[s] - (dy[s] + dy[s])) + 1F, 0F, -1F, squared, dx, dy);
                s = i - w + 1;
                t = (dx[s] - dy[s]) + 1F;
                update(i, s, t + t + squared[s], 1F, -1F, squared, dx, dy);
                left(i, squared, dx, dy);
            }
            for (int x = w - 2; x >= 1; x--) {
                int i = y * w + x;
                if (!seed[i]) right(i, squared, dx, dy);
            }
        }
        // Preserve the original pointer traversal, including its wrapped border cells.
        int start = (h - 2) * w - 1;
        for (int row = 0; row < h - 2; row++, start -= w) {
            int i = start;
            for (int x = 0; x < w - 2; x++, i++) {
                if (!seed[i]) left(i, squared, dx, dy);
            }
            i--;
            for (int x = 0; x < w - 2; x++, i--) {
                if (seed[i]) continue;
                right(i, squared, dx, dy);
                int s = i + w - 1;
                float t = (dx[s] - dy[s]) - 1F;
                update(i, s, squared[s] - (t + t), -1F, 1F, squared, dx, dy);
                s = i + w;
                update(i, s, dy[s] + dy[s] + squared[s] + 1F, 0F, 1F, squared, dx, dy);
                s = i + w + 1;
                t = dy[s] + dx[s] + 1F;
                update(i, s, t + t + squared[s], 1F, 1F, squared, dx, dy);
            }
        }
        int outWidth = w - 2, outHeight = h - 2, stride = (outWidth + 3) & ~3;
        byte[] pixels = new byte[stride * outHeight];
        for (int y = 0; y < outHeight; y++) {
            for (int x = 0; x < outWidth; x++) {
                int i = (y + 1) * w + x + 1;
                float distance = sqrt(squared[i]);
                if (alpha[i] > 0.5F) distance = -distance;
                int value = distance <= -4F ? 255 : distance > 4F ? 0
                        : (int) (((4F - distance) * 128F) / 4F);
                pixels[y * stride + x] = (byte) value;
            }
        }
        return new Field(outWidth, outHeight, stride, pixels);
    }

    private static void left(int i, float[] squared, float[] dx, float[] dy) {
        int s = i - 1;
        update(i, s, (squared[s] - (dx[s] + dx[s])) + 1F, -1F, 0F, squared, dx, dy);
    }

    private static void right(int i, float[] squared, float[] dx, float[] dy) {
        int s = i + 1;
        update(i, s, dx[s] + dx[s] + squared[s] + 1F, 1F, 0F, squared, dx, dy);
    }

    private static void update(int i, int s, float candidate, float x, float y,
                               float[] squared, float[] dx, float[] dy) {
        if (candidate < squared[i]) {
            squared[i] = candidate;
            dx[i] = dx[s] + x;
            dy[i] = dy[s] + y;
        }
    }

    private static float edgeDistance(float gx, float gy, float alpha) {
        if (Math.abs(gx) <= EPSILON || Math.abs(gy) <= EPSILON) return 0.5F - alpha;
        float max = Math.max(Math.abs(gx), Math.abs(gy)), min = Math.min(Math.abs(gx), Math.abs(gy));
        if (min * 0.5F <= max * alpha) {
            if (max - min * 0.5F <= max * alpha) {
                return sqrt((max + max) * min * (1F - alpha)) - (min + max) * 0.5F;
            }
            return (0.5F - alpha) * max;
        }
        return (max + min) * 0.5F - sqrt((max + max) * min * alpha);
    }

    private static float sqrt(float value) {
        return (float) Math.sqrt(value);
    }

}
