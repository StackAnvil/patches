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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

public final class FaceCoverage {
    private FaceCoverage() {}

    public record Rectangle(double minU, double minV, double maxU, double maxV) {

        public Rectangle {
            if (!Double.isFinite(minU) || !Double.isFinite(minV) || !Double.isFinite(maxU) || !Double.isFinite(maxV)
                    || minU >= maxU || minV >= maxV) {
                throw new IllegalArgumentException("Invalid culling face rectangle");
            }
        }
    }

    public static boolean covers(final List<Rectangle> target, final List<Rectangle> covering) {
        if (target.isEmpty() || covering.isEmpty()) {
            return false;
        }
        for (Rectangle rectangle : target) {
            final TreeSet<Double> boundaries = new TreeSet<>(List.of(rectangle.minU(), rectangle.maxU()));
            for (Rectangle cover : covering) {
                if (cover.minU() > rectangle.minU() && cover.minU() < rectangle.maxU()) {
                    boundaries.add(cover.minU());
                }
                if (cover.maxU() > rectangle.minU() && cover.maxU() < rectangle.maxU()) {
                    boundaries.add(cover.maxU());
                }
            }
            final List<Double> columns = new ArrayList<>(boundaries);
            for (int column = 1; column < columns.size(); column++) {
                final double min = columns.get(column - 1);
                final double max = columns.get(column);
                final List<Rectangle> intervals = covering.stream().filter(cover -> cover.minU() <= min && cover.maxU() >= max)
                        .sorted(Comparator.comparingDouble(Rectangle::minV)).toList();
                double reached = rectangle.minV();
                for (Rectangle interval : intervals) {
                    if (interval.minV() > reached) {
                        break;
                    }
                    reached = Math.max(reached, interval.maxV());
                    if (reached >= rectangle.maxV()) {
                        break;
                    }
                }
                if (reached < rectangle.maxV()) {
                    return false;
                }
            }
        }
        return true;
    }
}
