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
package net.pistonmaster.stackanvil.movement;

/** Native post-collision motion cutoff, before the retained friction is applied. */
public final class MotionFriction {

    private MotionFriction() {
    }

    public static boolean belowCutoff(final float velocity) {
        return Math.abs(velocity) <= 0x1.0p-23F;
    }

    public static float apply(final float velocity, final float friction) {
        // Select the multiplier first, retaining the native signed zero and NaN behavior.
        return (belowCutoff(velocity) ? 0F : friction) * velocity;
    }

}
