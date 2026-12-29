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
package net.pistonmaster.stackanvil.blocks;

/** Native position-seeded block offsets. Ranges are stored in block units. */
public record CustomBlockOffset(Axis x, Axis y, Axis z) {

    public static final Axis ZERO = new Axis(0, 0, 0);
    public static final CustomBlockOffset NONE = new CustomBlockOffset(ZERO, ZERO, ZERO);

    public CustomBlockOffset {
        if (x == null || y == null || z == null) {
            throw new IllegalArgumentException("Missing custom block offset axis");
        }
    }

    /** The native seed uses signed X/Z coordinates; height does not enter it. */
    public Offset at(final int blockX, final int blockY, final int blockZ) {
        final long raw = (long) blockZ * 0x6EBFFF5L ^ (long) blockX * 0x2FC20FL;
        final long seed = (long) (int) (raw * (raw * 0x285B825L + 11) >>> 16) ^ 0x6A09E667F3BCC909L;
        long a = mix(seed);
        long b = mix(seed + 0x9E3779B97F4A7C15L);
        if ((a | b) == 0) {
            a = 0x9E3779B97F4A7C15L;
            b = 0x6A09E667F3BCC909L;
        }
        final float offsetX = this.x.sample(unit(a, b));
        long difference = b ^ a;
        a = Long.rotateLeft(a, 49) ^ difference ^ difference << 21;
        b = Long.rotateLeft(difference, 28);
        final float offsetY = this.y.sample(unit(a, b));
        difference = b ^ a;
        a = Long.rotateLeft(a, 49) ^ difference ^ difference << 21;
        b = Long.rotateLeft(difference, 28);
        return new Offset(offsetX, offsetY, this.z.sample(unit(a, b)));
    }

    private static long mix(long value) {
        value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
        value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
        return value ^ value >>> 31;
    }

    private static float unit(final long a, final long b) {
        return (Long.rotateLeft(a + b, 17) + a >>> 40) * 0x1.0P-24F;
    }

    public record Axis(float min, float max, long steps) {
        public Axis {
            if (!Float.isFinite(min) || !Float.isFinite(max) || steps < 0 || steps > 0xFFFFFFFFL) {
                throw new IllegalArgumentException("Invalid custom block offset range");
            }
        }

        private float sample(final float unit) {
            if (this.min >= this.max) {
                return this.min;
            }
            if (this.steps == 1) {
                return (this.min + this.max) * 0.5F;
            }
            if (this.steps == 0) {
                return this.min + (this.max - this.min) * unit;
            }
            return this.min + (float) Math.floor(unit * (float) this.steps) * ((this.max - this.min) / (float) (this.steps - 1));
        }
    }

    public record Offset(float x, float y, float z) {
    }

}
