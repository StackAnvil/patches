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

import com.google.gson.JsonElement;
import java.util.stream.IntStream;

/** A bounded set of cell views retains the complete source's indices and scroll extent. */
public record GridWindow(String key, int size, int start, int count, int retainedStart, int retainedCount, float cellWidth, float cellHeight) {
    public static GridWindow from(final UiScene.Node node) {
        if (!node.has("collection_window_key")) return null;
        final String key = node.string("collection_window_key", "");
        final int size = integer(node.get("collection_size"));
        final int start = integer(node.get("collection_start"));
        final int count = integer(node.get("collection_count"));
        final int retainedStart = node.has("collection_retained_start") ? integer(node.get("collection_retained_start")) : 0;
        final int retainedCount = node.has("collection_retained_count") ? integer(node.get("collection_retained_count")) : 0;
        final float width = NativeUiLayout.vector(node, "collection_cell_size", 0, 0);
        final float height = NativeUiLayout.vector(node, "collection_cell_size", 1, 0);
        if (!node.type().equals("grid") || !node.string("grid_rescaling_type", "").equals("horizontal")
                || node.string("grid_fill_direction", "horizontal").equals("vertical") || node.has("grid_dimensions")
                || key.isEmpty() || key.length() > 16384 || size < 1 || size > 8192
                || start < 0 || start >= size || count < 1 || count > size - start || width <= 0 || height <= 0
                || retainedStart < 0 || retainedStart >= size || retainedCount < 0 || retainedCount > size - retainedStart)
            throw new IllegalArgumentException("Invalid native collection window");
        if (retainedCount == 0 && retainedStart != 0) throw new IllegalArgumentException("Invalid retained range");
        final var indices = IntStream.concat(
                IntStream.range(start, start + count),
                IntStream.range(retainedStart, retainedStart + retainedCount))
                .distinct().sorted().boxed().toList();
        if (indices.size() != node.children().size()) throw new IllegalArgumentException("Native collection window lost its cell views");
        for (int index = 0; index < node.children().size(); index++)
            if (integer(node.children().get(index).get("collection_index")) != indices.get(index))
                throw new IllegalArgumentException("Native collection window lost its source index");
        return new GridWindow(key, size, start, count, retainedStart, retainedCount, width, height);
    }

    private static int integer(final JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Invalid native collection window integer");
        try { return value.getAsBigDecimal().intValueExact(); }
        catch (final ArithmeticException invalid) { throw new IllegalArgumentException("Invalid native collection window integer", invalid); }
    }
}
