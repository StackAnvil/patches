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
package net.pistonmaster.stackanvil.camera;

import java.util.List;

/** A core-resolved fade timeline. Elapsed time is relative to its first point. */
public record CameraFadeState(float red, float green, float blue, float elapsed, List<Point> points) {

    public static final String CHANNEL = "viabedrock:camera_fade";
    public static final CameraFadeState EMPTY = new CameraFadeState(0, 0, 0, 0, List.of());
    public CameraFadeState {
        points = List.copyOf(points);
        if (!Float.isFinite(red) || !Float.isFinite(green) || !Float.isFinite(blue)
                || !Float.isFinite(elapsed) || elapsed < 0 || points.size() > 64) {
            throw new IllegalArgumentException("Invalid camera fade state");
        }
        float previous = -1;
        for (final Point point : points) {
            if (!Float.isFinite(point.time) || point.time < 0 || point.time < previous
                    || !Float.isFinite(point.alpha) || point.alpha < 0 || point.alpha > 1) {
                throw new IllegalArgumentException("Invalid camera fade point");
            }
            previous = point.time;
        }
    }

    public float alpha(final float time) {
        if (this.points.isEmpty() || time < 0 || time >= this.points.getLast().time) {
            return 0;
        }
        float previousTime = 0;
        float previousAlpha = 0;
        for (final Point point : this.points) {
            if (point.time - .0001F <= time) {
                if (time <= point.time + .0001F) {
                    return point.alpha;
                }
                previousTime = point.time;
                previousAlpha = point.alpha;
            } else {
                final float progress = (time - previousTime) / (point.time - previousTime);
                return progress >= 0 && progress <= 1 ? previousAlpha + (point.alpha - previousAlpha) * progress : point.alpha;
            }
        }
        return 0;
    }

    public record Point(float time, float alpha) { }

}
