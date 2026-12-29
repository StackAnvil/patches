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

package net.pistonmaster.stackanvil.structures;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class StructurePreview {

    private StructurePreview() {
    }

    public static final int FRAME_VOLUME = 4 * 4096;

    private record Corner(int x, int y, int z) {}

    public record Bounds(int x, int y, int z, int endX, int endY, int endZ) {}

    public record Region(Bounds bounds, int volume, boolean blocks, boolean entities, boolean players) {
        public static Region read(final JsonElement properties) {
            if (properties == null || !properties.isJsonObject()) return null;
            final var bag = properties.getAsJsonObject();
            final var from = corner(bag.get("#bottom_left_block"));
            final var to = corner(bag.get("#top_right_block"));
            if (from == null || to == null) return null;
            // The upper corner is the far face of the region, not another block to include.
            final var bounds = new Bounds(from.x(), from.y(), from.z(), to.x(), to.y(), to.z());
            final double volume = Math.abs((double) to.x() - from.x()) * Math.abs((double) to.y() - from.y()) * Math.abs((double) to.z() - from.z());
            if (volume < 1 || volume > FRAME_VOLUME) return null;
            return new Region(bounds, (int) volume, !flag(bag, "#remove_blocks"), flag(bag, "#include_entities"), flag(bag, "#include_players"));
        }

        private static boolean flag(final JsonObject bag, final String key) {
            final var value = bag.get(key);
            return value != null && value.isJsonPrimitive() && (value.getAsJsonPrimitive().isNumber()
                    ? value.getAsDouble() != 0 : value.getAsBoolean());
        }

        private static Corner corner(final JsonElement value) {
            if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != 3) return null;
            final int[] xyz = new int[3];
            for (int i = 0; i < 3; i++) {
                final var part = value.getAsJsonArray().get(i);
                if (!part.isJsonPrimitive() || !part.getAsJsonPrimitive().isNumber()) return null;
                final double n = part.getAsDouble();
                if (n != Math.rint(n) || Math.abs(n) > (i == 1 ? 2048 : 30_000_000)) return null;
                xyz[i] = (int) n;
            }
            return new Corner(xyz[0], xyz[1], xyz[2]);
        }
    }
}
