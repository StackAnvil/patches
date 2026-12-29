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

/** Fixed-boom orientation and attachment space, independent of orbit input and actor yaw. */
public final class CameraFixedBoom {

    private CameraFixedBoom() {
    }

    public static Vector offset(final float radius, final float pitch, final float yaw) {
        // Native uses a stored upper-pitch polar constant and computes the lower boundary separately.
        final float polar = pitch > 89.9F ? .0017453432083129883F
                : -(Math.max(pitch, -89.9F) * CameraPose.DEGREES - CameraPose.PI * .5F);
        final float azimuth = yaw * CameraPose.DEGREES;
        final float sine = (float) Math.sin(polar);
        return new Vector((float) Math.cos(azimuth) * radius * sine,
                (float) Math.cos(polar) * radius, (float) Math.sin(azimuth) * radius * sine);
    }

    public static float attachmentYaw(final float yaw) {
        float wrapped = ((yaw + 90F) + 180F) % 360F;
        if (wrapped < 0) {
            wrapped += 360F;
        }
        return wrapped - 180F;
    }

}
