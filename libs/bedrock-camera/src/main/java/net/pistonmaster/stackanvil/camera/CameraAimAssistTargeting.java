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

import java.util.List;
import java.util.Objects;

/** Native non-debug ranking after geometry, exclusion and obstruction queries produce candidates. */
public final class CameraAimAssistTargeting {

    private CameraAimAssistTargeting() {
    }

    /** Packet mode zero ranks angles; every nonzero mode ranks distance. */
    public static float score(final Vector origin, final Vector direction, final Vector point,
                              final float scale, final int mode) {
        final float dx = point.x() - origin.x();
        final float dy = point.y() - origin.y();
        final float dz = point.z() - origin.z();
        if (mode != 0) {
            final float x = dx * scale;
            final float y = dy * scale;
            final float z = dz * scale;
            return z * z + (y * y + x * x);
        }
        final float length = (float) Math.sqrt(dz * dz + (dy * dy + dx * dx));
        final float nx = length < .0001F ? 0 : dx / length;
        final float ny = length < .0001F ? 0 : dy / length;
        final float nz = length < .0001F ? 0 : dz / length;
        final float dot = nz * direction.z() + (ny * direction.y() + nx * direction.x());
        // This cubic is the native angle approximation. acos changes target ordering.
        return scale * (dot * -.87266463F + -.6981317F * dot * dot * dot + 1.5707964F);
    }

    /** Actor priority packet values and resolved block priorities use the same float conversion. */
    public static float priorityScale(final int priority) {
        return Math.clamp(1.1F - (float) priority * .01F, .1F, 1.1F);
    }

    /** Native treats scales within this tolerance of the zero-priority scale as ineligible. */
    public static boolean eligible(final float scale) {
        return Float.isFinite(scale) && Math.abs(scale - 1.1F) > .00001F;
    }

    /**
     * Retains the first point and candidate on equal scores. Callers supply native candidate order,
     * with block candidates before entity candidates, and filter excluded or obstructed targets.
     * Debug-mode alternate-target sorting and final interaction hit construction are separate steps.
     */
    public static <T> Selection<T> select(final Vector origin, final Vector direction, final int mode,
                                         final Iterable<Candidate<T>> candidates) {
        Selection<T> selected = null;
        float bestScore = Float.MAX_VALUE;
        for (final Candidate<T> candidate : candidates) {
            if (!eligible(candidate.scale)) {
                continue;
            }
            for (final Vector point : candidate.points) {
                final float score = score(origin, direction, point, candidate.scale, mode);
                if (score < bestScore) {
                    selected = new Selection<>(candidate.identity, point, score);
                    bestScore = score;
                }
            }
        }
        return selected;
    }

    /** Blocks supply visible face points; entities supply their picking-box center. */
    public record Candidate<T>(T identity, List<Vector> points, float scale) {
        public Candidate {
            Objects.requireNonNull(identity);
            points = List.copyOf(points);
            if (points.size() > 3 || !Float.isFinite(scale)) {
                throw new IllegalArgumentException("Invalid aim-assist candidate");
            }
        }
    }

    public record Selection<T>(T identity, Vector position, float score) {
    }

}
