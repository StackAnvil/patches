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
package net.pistonmaster.stackanvil.jsonui;

import java.util.List;
import java.util.stream.IntStream;

public record CollectionWindow(int start, int count, int retainedStart, int retainedCount) {
    public CollectionWindow(final int start, final int count) {
        this(start, count, 0, 0);
    }

    public CollectionWindow {
        if (start < 0 || start > 8192 || count < 1 || count > 8192
                || retainedStart < 0 || retainedStart > 8192 || retainedCount < 0 || retainedCount > 8192
                || retainedCount == 0 && retainedStart != 0) {
            throw new IllegalArgumentException("Invalid UI collection window");
        }
    }

    public List<Integer> indices(final int size) {
        if (size < 0 || size > 8192) {
            throw new IllegalArgumentException("Invalid UI collection size");
        }
        return IntStream.concat(range(this.start, this.count, size), range(this.retainedStart, this.retainedCount, size))
                .distinct().sorted().boxed().toList();
    }

    private static IntStream range(final int start, final int count, final int size) {
        if (size == 0 || count == 0) {
            return IntStream.empty();
        }
        final int first = Math.min(start, size - 1);
        return IntStream.range(first, Math.min(size, first + count));
    }
}
