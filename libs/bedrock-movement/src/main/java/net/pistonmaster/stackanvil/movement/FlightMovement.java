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

/** Native player flight input and drag, with separate float operations. */
public final class FlightMovement {

    private FlightMovement() {
    }

    /** Flying removes the native physical jump tag without clearing vertical input requests. */
    public static boolean isJumping(final boolean jumpRequested, final boolean flying) {
        return jumpRequested && !flying;
    }

    public static boolean creative(final int gameType, final int levelGameType) {
        return gameType == 1 || gameType == 5 && levelGameType == 1;
    }

    public static boolean idle(final float inputX, final float inputZ) {
        return Math.max(Math.abs(inputX), Math.abs(inputZ)) < 0.01F;
    }

    /** The two slow requests belong to MoveInputState, separately from WantUp and WantDown. */
    public static float verticalInput(float velocity, final float inputX, final float inputZ,
                                     final boolean flying, final boolean wantUp, final boolean wantDown,
                                     final boolean wantUpSlow, final boolean wantDownSlow,
                                     final FlightMovementContext context) {
        if (!flying) {
            return velocity;
        }
        if (idle(inputX, inputZ) && creative(context.gameType(), context.levelGameType())
                && !wantUp && !wantDown && !wantUpSlow && !wantDownSlow) {
            velocity *= 0.375F;
        }
        if (wantUp && wantDown) {
            return 0F;
        }
        float change = wantUp ? 0.15F : 0F;
        if (wantUpSlow) {
            change += 0.05F;
        }
        if (wantDown) {
            change += -0.22F;
        }
        if (wantDownSlow) {
            change += -0.15F;
        }
        return change * context.verticalSpeed() + velocity;
    }

    /** Evaluated after collision resolution; the native drag attribute can change the retained fraction. */
    public static float verticalDrag(final float velocity, final float dragModifier) {
        return Math.max(0F, 1F - Math.max(0F, 0.39999998F * dragModifier)) * velocity;
    }

    /** Native friction consumes the override only on idle input, after the vertical drag stage. */
    public static MotionVector finish(final MotionVector motion, final float friction, final float inputX, final float inputZ,
                                   final FlightMovementContext context) {
        final float horizontal;
        if (idle(inputX, inputZ)) {
            horizontal = (friction * (creative(context.gameType(), context.levelGameType()) ? 0.375F : 0.75F)) * 0.91F;
        } else {
            horizontal = context.legacyFriction() ? (friction * context.frictionModifier()) * 0.91F
                    : retainedFriction(friction, context.dragModifier()) * retainedFriction(0.91F, context.dragModifier());
        }
        return new MotionVector(MotionFriction.apply(motion.x(), horizontal), verticalDrag(motion.y(), context.dragModifier()), MotionFriction.apply(motion.z(), horizontal));
    }

    private static float retainedFriction(final float base, final float modifier) {
        return Math.max(0F, 1F - Math.max(0F, (1F - base) * modifier));
    }

}
