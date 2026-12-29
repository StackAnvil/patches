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

import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

import java.util.ArrayList;
import java.util.List;

/** Compiled spline channels. Rotation values use radians, as in native playback. */
public record CameraSplineProgram(float duration, boolean linear, List<Vector> points,
                                  List<Keyframe> progress, List<Keyframe> rotations) {

    public static final int MAX_ENTRIES = 4096;

    public CameraSplineProgram {
        points = List.copyOf(points);
        progress = List.copyOf(progress);
        rotations = List.copyOf(rotations);
        if (!Float.isFinite(duration) || duration < 0 || points.size() < (linear ? 3 : 4)
                || points.size() > MAX_ENTRIES || progress.size() > MAX_ENTRIES
                || rotations.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid camera spline program");
        }
    }

    /** Running requests retain their channels when a new curve and duration arrive. */
    public CameraSplineProgram withPreviousChannels(final CameraSplineProgram previous) {
        if (previous == null) {
            return this;
        }
        return new CameraSplineProgram(this.duration, this.linear, this.points,
                append(previous.progress, this.progress), append(previous.rotations, this.rotations));
    }

    private static List<Keyframe> append(final List<Keyframe> previous, final List<Keyframe> next) {
        if (previous.size() + next.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Too many retained camera spline keyframes");
        }
        final List<Keyframe> result = new ArrayList<>(previous.size() + next.size());
        result.addAll(previous);
        result.addAll(next);
        return result;
    }

    public record Keyframe(Vector value, float time, CameraEase ease) {
        public Keyframe {
            if (value == null || !Float.isFinite(time) || ease == null) {
                throw new IllegalArgumentException("Invalid camera spline keyframe");
            }
        }
    }

}
