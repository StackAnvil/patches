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
package net.pistonmaster.stackanvil.structures;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class StructureSettings {

    private StructureSettings() {
    }

    public record Position(int x, int y, int z) {}
    public record Area(Position offset, Position size) {}

    /** Keep an out-of-range Bedrock setting when the editor returned the unchanged clamped value. */
    public static int mergeAxis(int bedrock, int edited, int min, int max) {
        return edited == Math.max(min, Math.min(max, bedrock)) ? bedrock : edited;
    }

    public static Optional<Area> detect(Position origin, List<Position> positions) {
        List<Position> corners = new ArrayList<>(positions);
        if (corners.isEmpty()) {
            return Optional.empty();
        }
        if (corners.size() == 1) {
            corners.add(origin);
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Position corner : corners) {
            minX = Math.min(minX, corner.x());
            minY = Math.min(minY, corner.y());
            minZ = Math.min(minZ, corner.z());
            maxX = Math.max(maxX, corner.x());
            maxY = Math.max(maxY, corner.y());
            maxZ = Math.max(maxZ, corner.z());
        }
        if (maxX - minX < 2 || maxY - minY < 2 || maxZ - minZ < 2) {
            return Optional.empty();
        }
        return Optional.of(new Area(
                new Position(minX - origin.x() + 1, minY - origin.y() + 1, minZ - origin.z() + 1),
                new Position(maxX - minX - 1, maxY - minY - 1, maxZ - minZ - 1)));
    }
}
