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
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;
import java.util.stream.StreamSupport;

public final class PaletteIndices {

    private PaletteIndices() {
    }

    public static void extendTop(IntUnaryOperator source, ObjIntConsumer<Integer> destination) {
        for (int column = 0; column < 4096; column += 16) {
            int top = source.applyAsInt(column + 15);
            for (int y = 0; y < 15; y++) destination.accept(column + y, top);
        }
    }

    public static <T> int[] resolve(Iterable<T> persistent, ToIntFunction<T> lookup) {
        return StreamSupport.stream(persistent.spliterator(), false).mapToInt(lookup).toArray();
    }
}
