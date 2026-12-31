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

import net.pistonmaster.cubeconverter.molang.BedrockTrigonometry;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting.Candidate;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import net.pistonmaster.stackanvil.camera.CameraRaycast.Box;

import java.util.ArrayList;
import java.util.List;

/** Native eye-space candidate geometry, independent of actor enumeration and world obstruction. */
public record CameraAimAssistFrustum(Vector origin, Vector direction, Vector farCenter, Vector right, Vector up,
                                     float horizontalExtent, float verticalExtent, float distance, List<Plane> planes) {

    public CameraAimAssistFrustum {
        planes = List.copyOf(planes);
        if (planes.size() != 5) {
            throw new IllegalArgumentException("Aim-assist geometry requires five planes");
        }
    }

    /** Wire angle X controls the vertical extent and angle Y controls the horizontal extent. */
    public static CameraAimAssistFrustum create(final Vector origin, final Vector direction,
                                                 final float angleX, final float angleY, final float distance) {
        if (!Float.isFinite(angleX) || !Float.isFinite(angleY) || !Float.isFinite(distance)
                || angleX < 10 || angleX > 90 || angleY < 10 || angleY > 90 || distance < 1 || distance > 16) {
            throw new IllegalArgumentException("Invalid aim-assist geometry settings");
        }
        final float rx = direction.y() * 0 + direction.z();
        final float ry = direction.z() * 0 - direction.x() * 0;
        final float rz = -direction.x() - direction.y() * 0;
        final float length = (float) Math.sqrt(rz * rz + (ry * ry + rx * rx));
        final Vector right = length < .0001F ? Vector.ZERO : new Vector(rx / length, ry / length, rz / length);
        final Vector up = cross(direction, right);
        final float horizontal = tangent(angleY * .5F * CameraPose.DEGREES) * distance;
        final float vertical = tangent(angleX * .5F * CameraPose.DEGREES) * distance;
        final Vector far = origin.add(scale(direction, distance));
        final Vector rightOffset = scale(right, horizontal);
        final Vector upOffset = scale(up, vertical);
        final Vector topLeft = far.subtract(rightOffset).add(upOffset);
        final Vector topRight = far.add(rightOffset).add(upOffset);
        final Vector bottomLeft = far.subtract(rightOffset).subtract(upOffset);
        final Vector bottomRight = far.add(rightOffset).subtract(upOffset);
        return new CameraAimAssistFrustum(origin, direction, far, right, up, horizontal, vertical, distance, List.of(
                plane(cross(topLeft.subtract(origin), bottomLeft.subtract(topLeft)), origin),
                plane(cross(origin.subtract(topRight), bottomRight.subtract(topRight)), origin),
                plane(cross(bottomRight.subtract(bottomLeft), origin.subtract(bottomRight)), origin),
                plane(cross(origin.subtract(topLeft), topRight.subtract(origin)), origin),
                new Plane(-direction.x(), -direction.y(), -direction.z(), dot(far, direction))));
    }

    /** Native point tests exclude the boundaries of all four sides and the far plane. */
    public boolean contains(final Vector point) {
        for (final Plane plane : this.planes) {
            if (!plane.contains(point)) {
                return false;
            }
        }
        return true;
    }

    /** Tests the box point nearest the eye, before using the box center for ranking. */
    public boolean accepts(final Box box) {
        final float x = clamp(this.origin.x(), box.minX(), box.maxX());
        final float y = clamp(this.origin.y(), box.minY(), box.maxY());
        final float z = clamp(this.origin.z(), box.minZ(), box.maxZ());
        final float dx = this.origin.x() - x;
        final float dy = this.origin.y() - y;
        final float dz = this.origin.z() - z;
        return dz * dz + (dy * dy + dx * dx) < this.distance * this.distance && this.contains(new Vector(x, y, z));
    }

    /**
     * Sub-hitboxes replace generic picking boxes; nonempty lists suppress fallback even when none qualify.
     * Native checks the 101-candidate threshold once per actor, so one actor can append multiple boxes at 100.
     * Actor exclusions and obstruction must be resolved by the caller.
     */
    public <T> List<Candidate<T>> candidates(final T identity, final List<Box> subHitboxes, final List<Box> pickingBoxes,
                                            final Box fallback, final int existingCount, final float scale) {
        if (existingCount < 0) {
            throw new IllegalArgumentException("Invalid aim-assist candidate count");
        }
        if (existingCount >= 101) {
            return List.of();
        }
        final List<Box> boxes = !subHitboxes.isEmpty() ? subHitboxes : !pickingBoxes.isEmpty() ? pickingBoxes : List.of(fallback);
        final List<Candidate<T>> result = new ArrayList<>();
        for (final Box box : boxes) {
            if (this.accepts(box)) {
                result.add(new Candidate<>(identity, List.of(new Vector(
                        (box.maxX() - box.minX()) * .5F + box.minX(),
                        (box.maxY() - box.minY()) * .5F + box.minY(),
                        (box.maxZ() - box.minZ()) * .5F + box.minZ())), scale));
            }
        }
        return List.copyOf(result);
    }

    private static float clamp(final float value, final float min, final float max) {
        return max < value ? max : value <= min ? min : value;
    }

    private static float tangent(final float radians) {
        return BedrockTrigonometry.sine(radians) / BedrockTrigonometry.cosine(radians);
    }

    private static Vector scale(final Vector v, final float factor) {
        return new Vector(v.x() * factor, v.y() * factor, v.z() * factor);
    }

    private static Vector cross(final Vector a, final Vector b) {
        return new Vector(a.y() * b.z() - a.z() * b.y(), a.z() * b.x() - a.x() * b.z(), a.x() * b.y() - a.y() * b.x());
    }

    private static float dot(final Vector a, final Vector b) {
        return a.z() * b.z() + (a.y() * b.y() + a.x() * b.x());
    }

    private static Plane plane(final Vector normal, final Vector origin) {
        return new Plane(normal.x(), normal.y(), normal.z(), -dot(origin, normal));
    }

    public record Plane(float x, float y, float z, float offset) {
        public boolean contains(final Vector point) {
            return this.z * point.z() + (this.y * point.y() + this.x * point.x()) + this.offset > 0;
        }
    }

}
