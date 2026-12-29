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

package net.pistonmaster.stackanvil.particles;

import org.joml.Vector3f;

import java.util.List;

/** Sweeps a particle against candidate boxes and updates its end point and velocity in place. */
public record ParticleCollision(float radius, float restitution) {
    public record Box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        public float min(final int axis) { return axis == 0 ? this.minX : axis == 1 ? this.minY : this.minZ; }
        public float max(final int axis) { return axis == 0 ? this.maxX : axis == 1 ? this.maxY : this.maxZ; }
    }

    public int sweep(final Vector3f start, final Vector3f end, final Vector3f velocity, final List<Box> boxes) {
        final Vector3f minimum = new Vector3f(Math.min(start.x, end.x) - this.radius,
                Math.min(start.y, end.y) - this.radius, Math.min(start.z, end.z) - this.radius);
        final Vector3f maximum = new Vector3f(Math.max(start.x, end.x) + this.radius,
                Math.max(start.y, end.y) + this.radius, Math.max(start.z, end.z) + this.radius);
        final Vector3f delta = new Vector3f(end).sub(start);
        float first = Float.MAX_VALUE;
        int axis = -1;
        final float[] near = new float[3], far = new float[3];
        for (final Box box : boxes) {
            boolean admitted = true;
            for (int dimension = 0; dimension < 3; dimension++) {
                if (!(minimum.get(dimension) < box.max(dimension) && box.min(dimension) < maximum.get(dimension))) {
                    admitted = false;
                    break;
                }
                final float lower = box.min(dimension) - this.radius, upper = box.max(dimension) + this.radius;
                if (Math.abs(delta.get(dimension)) >= Math.ulp(1F)) {
                    final float inverse = 1F / delta.get(dimension);
                    final float from = (lower - start.get(dimension)) * inverse, to = (upper - start.get(dimension)) * inverse;
                    near[dimension] = Math.min(from, to);
                    far[dimension] = Math.max(from, to);
                } else {
                    if (end.get(dimension) <= lower || upper <= end.get(dimension)) { admitted = false; break; }
                    near[dimension] = -Float.MAX_VALUE;
                    far[dimension] = Float.MAX_VALUE;
                }
            }
            if (!admitted) continue;
            final int candidate = near[0] > near[1] && near[0] > near[2] ? 0 : near[1] > near[2] ? 1 : 2;
            final float time = near[candidate];
            if (!(time >= 0 && time <= 1 && time <= far[0] && time <= far[1] && time <= far[2])) continue;
            final float biased = time != 1 && time > 0x1.0p-15F ? time - 0x1.0p-15F : time;
            if (biased < first) { first = biased; axis = candidate; }
        }
        if (axis >= 0) {
            final float correction = (1 - first) * -delta.get(axis);
            end.setComponent(axis, end.get(axis) + correction);
            velocity.setComponent(axis, -velocity.get(axis) * this.restitution);
        }
        return axis;
    }
}
