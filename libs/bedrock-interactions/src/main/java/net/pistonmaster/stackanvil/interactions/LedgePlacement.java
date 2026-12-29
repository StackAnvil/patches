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

package net.pistonmaster.stackanvil.interactions;

public final class LedgePlacement {

    private LedgePlacement() {
    }

    public enum Face { NORTH, SOUTH, EAST, WEST }
    public record Point(double x, double y, double z) {
        Point subtract(Point other) { return new Point(x - other.x, y - other.y, z - other.z); }
    }
    public record Hit(Point cursor, Face face) {}

    public static Hit project(int supportX, int supportY, int supportZ, Point eye, Point end, float pitch) {
        final double top = supportY + 1;
        // Compare pitch directly. The client view vector rounds a 45-degree ray slightly above the cutoff.
        if (pitch < 45F || end.y > top || eye.y <= top) {
            return null;
        }
        final Point ray = end.subtract(eye);
        final double scale = (eye.y - top) / -ray.y;
        final double x = eye.x + ray.x * scale;
        final double z = eye.z + ray.z * scale;
        final int left = supportX;
        final int north = supportZ;
        final boolean crossesX = x < left || x >= left + 1;
        final boolean crossesZ = z < north || z >= north + 1;
        if (!crossesX && !crossesZ) {
            return null;
        }
        // A diagonal miss follows the view direction, even off center. Float rounding can split
        // exact corner ties, which native resolves in east, Z, west order.
        final double difference = Math.abs(ray.x) - Math.abs(ray.z);
        final boolean alongX = Math.abs(difference) < 1E-6 ? ray.x > 0 : difference > 0;
        final Face face = alongX ? (ray.x > 0 ? Face.EAST : Face.WEST)
            : (ray.z > 0 ? Face.SOUTH : Face.NORTH);
        final double edgeX = left + (ray.x > 0 ? 1 : 0);
        final double edgeZ = north + (ray.z > 0 ? 1 : 0);
        final double exit = alongX ? (edgeX - eye.x) / ray.x : (edgeZ - eye.z) / ray.z;
        final Point cursor = new Point(alongX ? edgeX : Math.clamp(eye.x + ray.x * exit, left, left + 1D), top,
            alongX ? Math.clamp(eye.z + ray.z * exit, north, north + 1D) : edgeZ);
        return new Hit(cursor, face);
    }
}
