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
package net.pistonmaster.stackanvil.chunks;

public final class ChunkWindow {

    private ChunkWindow() {
    }

    public static boolean contains(final int x, final int z, final int centerX, final int centerZ, final int radius) {
        return Math.abs((long) x - centerX) <= radius && Math.abs((long) z - centerZ) <= radius;
    }

    public static long distanceSquared(final int x, final int z, final int centerX, final int centerZ) {
        final long dx = (long) x - centerX;
        final long dz = (long) z - centerZ;
        return dx * dx + dz * dz;
    }

    public static int compare(final int centerX, final int centerZ, final int x, final int y, final int z,
                              final int otherX, final int otherY, final int otherZ) {
        int result = Long.compare(distanceSquared(x, z, centerX, centerZ), distanceSquared(otherX, otherZ, centerX, centerZ));
        if (result == 0) result = Integer.compare(x, otherX);
        if (result == 0) result = Integer.compare(z, otherZ);
        return result == 0 ? Integer.compare(y, otherY) : result;
    }
}
