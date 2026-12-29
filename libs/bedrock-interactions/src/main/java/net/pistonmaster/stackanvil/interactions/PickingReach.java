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

public final class PickingReach {

    private PickingReach() {
    }

    public static boolean actor(double x, double y, double z, double squaredReach,
                                double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0D), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0D), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0D), z - maxZ);
        return dx * dx + dy * dy + dz * dz <= squaredReach;
    }

    public static boolean block(double eyeX, double eyeY, double eyeZ, double reach, int bx, int by, int bz) {
        float x = (float) eyeX - (bx + .5F);
        float y = (float) eyeY - (by + .5F);
        float z = (float) eyeZ - (bz + .5F);
        float range = (float) reach;
        return x * x + y * y + z * z < range * range;
    }
}
