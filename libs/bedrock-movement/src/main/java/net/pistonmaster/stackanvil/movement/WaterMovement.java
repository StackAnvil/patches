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

/** Native 1.26.51 water acceleration and damping, including confirmed dolphin boosts. */
public final class WaterMovement {

    public static float acceleration(final float underwaterSpeed, final float walkingSpeed, final int depthStrider,
                                     final boolean onGround, final boolean boosted) {
        float level = Math.clamp(depthStrider, 0, 3);
        if (boosted) {
            // Boosted travel uses full enchantment efficiency even when airborne.
            return underwaterSpeed * ((level / 3F) * 0.3F + 0.7F) * 2F;
        }
        if (level == 0F) {
            return underwaterSpeed;
        }
        if (!onGround) {
            level *= 0.5F;
        }
        // Native multiplies before dividing. Using a precomputed fraction changes rounding.
        return underwaterSpeed + ((walkingSpeed - underwaterSpeed) * level) / 3F;
    }

    public static MotionVector damp(final MotionVector motion, final int depthStrider, final boolean onGround,
                                  final boolean sprinting, final float waterSlowdown, final boolean boosted) {
        float drag = sprinting ? 0.9F : waterSlowdown;
        if (!boosted) {
            float level = Math.clamp(depthStrider, 0, 3);
            if (!onGround) {
                level *= 0.5F;
            }
            drag += (0.54600006F - drag) * (level / 3F);
        }
        return new MotionVector(motion.x() * drag, motion.y() * 0.8F, motion.z() * drag);
    }

    /** Native SwimControl runs after vertical flight input and excludes actors that are jumping. */
    public static float swimmingVertical(final float velocity, final float lookY, final boolean swimming,
                                         final boolean flying, final boolean breathingInAir,
                                         final boolean breathingInLiquid, final boolean wantDownSlow) {
        if (!swimming) {
            return velocity;
        }
        if (lookY <= 0F || breathingInLiquid || flying && (!breathingInAir || wantDownSlow)) {
            final float rate = flying ? 1.3F : lookY < -0.2F ? 0.085F : 0.06F;
            return rate * (lookY - velocity) + velocity;
        }
        return 0F;
    }

    private WaterMovement() {
    }

}
