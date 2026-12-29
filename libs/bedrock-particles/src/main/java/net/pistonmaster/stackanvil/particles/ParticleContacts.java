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

import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import net.pistonmaster.stackanvil.particles.ParticleCollision.Box;

/** Resolve up to three contact axes per step. The caller supplies nearby world collision boxes. */
public final class ParticleContacts {
    private ParticleContacts() {}

    @FunctionalInterface
    public interface Terrain {
        List<Box> boxes(int x, int y, int z);
    }

    /** Updates position in world space and returns the last contact axis or -1. */
    public static int resolve(Vector3f previous, Vector3f position, Vector3f velocity, Vector3f translation,
                              long nanos, float dragPerSecond, float radius, float restitution, Terrain terrain) {
        final Vector3f start = new Vector3f(previous).add(translation);
        position.add(translation);
        final Vector3f displacement = new Vector3f(position).sub(start);
        final float distance = (float) Math.sqrt(displacement.x * displacement.x + displacement.y * displacement.y + displacement.z * displacement.z);
        if (distance > 1) {
            final float scale = 1F / distance;
            start.set(position.x - displacement.x * scale, position.y - displacement.y * scale, position.z - displacement.z * scale);
        }
        final List<Box> boxes = collect(start, position, terrain, radius);
        final float drag = ((float) nanos / 1_000_000_000F) * dragPerSecond;
        int lastAxis = -1;
        final var collision = new ParticleCollision(radius, restitution);
        for (int pass = 0; pass < 3; pass++) {
            final int axis = collision.sweep(start, position, velocity, boxes);
            if (axis < 0) break;
            lastAxis = axis;
            // Native drag removes speed in the contact plane once per collision pass.
            final Vector3f tangent = new Vector3f(velocity).setComponent(axis, 0);
            final float squared = tangent.x * tangent.x + tangent.y * tangent.y + tangent.z * tangent.z;
            float changeX = 0, changeY = 0, changeZ = 0;
            if (squared > 0) {
                final float length = (float) Math.sqrt(squared);
                final float remaining = Math.max(0, length - drag);
                final float x = length >= .0001F ? tangent.x / length : 0;
                final float y = length >= .0001F ? tangent.y / length : 0;
                final float z = length >= .0001F ? tangent.z / length : 0;
                changeX = x * remaining - tangent.x;
                changeY = y * remaining - tangent.y;
                changeZ = z * remaining - tangent.z;
            }
            velocity.add(changeX, changeY, changeZ);
        }
        return lastAxis;
    }

    private static List<Box> collect(final Vector3f start, final Vector3f end, final Terrain terrain, float radius) {
        final List<Box> result = new ArrayList<>();
        final int minX = Math.max(floor(Math.min(start.x, end.x) - radius), floor(start.x) - 1);
        final int minY = Math.max(floor(Math.min(start.y, end.y) - radius), floor(start.y) - 1);
        final int minZ = Math.max(floor(Math.min(start.z, end.z) - radius), floor(start.z) - 1);
        final int maxX = Math.min(floor(Math.max(start.x, end.x) + radius), floor(start.x) + 1);
        final int maxY = Math.min(floor(Math.max(start.y, end.y) + radius), floor(start.y) + 1);
        final int maxZ = Math.min(floor(Math.max(start.z, end.z) + radius), floor(start.z) + 1);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) for (int y = maxY; y >= minY; y--)
            result.addAll(terrain.boxes(x, y, z));
        return result;
    }

    private static int floor(final float value) { return (int) Math.floor(value); }
}
