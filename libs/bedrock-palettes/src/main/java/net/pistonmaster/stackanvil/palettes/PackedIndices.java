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
package net.pistonmaster.stackanvil.palettes;

import java.util.function.IntUnaryOperator;

public final class PackedIndices {

    private PackedIndices() {
    }

    public static int[] pack(int size, int bits, IntUnaryOperator source) {
        if (size < 0 || !valid(bits)) throw new IllegalArgumentException("Invalid palette dimensions");
        if (bits == 0) return new int[0];
        int perWord = 32 / bits;
        int[] words = new int[Math.ceilDiv(size, perWord)];
        for (int i = 0; i < size; i++) {
            int value = source.applyAsInt(i);
            if (value < 0 || value >= (1 << bits)) throw new IllegalArgumentException("Invalid palette index " + value);
            words[i / perWord] |= value << (i % perWord * bits);
        }
        return words;
    }

    public static int get(int[] words, int bits, int index) {
        if (!valid(bits) || index < 0) throw new IllegalArgumentException("Invalid palette access");
        if (bits == 0) return 0;
        int perWord = 32 / bits;
        return (words[index / perWord] >>> (index % perWord * bits)) & ((1 << bits) - 1);
    }

    private static boolean valid(int bits) {
        return bits >= 0 && bits <= 6 || bits == 8 || bits == 16;
    }
}
