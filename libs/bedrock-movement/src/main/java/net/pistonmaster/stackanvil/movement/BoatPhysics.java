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

package net.pistonmaster.stackanvil.movement;

public final class BoatPhysics {
    private BoatPhysics() {}

    public static final float PADDLE_FORCE = 0.01375F;
    public static final float PADDLE_SPEED = 2.9F;
    public static final float PADDLE_STROKE_SPEED = 3.0F;
    public static final int PADDLE_STROKE_TICKS = 10;
    public static final float PADDLE_TORQUE = 3F;
    public static final float TURN_SCALE = 10F;
    public static final float SLOW_TURN_BOOST = 1.6F;
    public static final double SLOW_SPEED = 0.1;
    public static final float NATIVE_LAND_REVERSE_FORCE = 0.0096F;
    public static final float NATIVE_FALL_DRAG = 0.98F;

    public static float nativeFriction(final float javaFriction, final float slip) {
        return slip * slip / javaFriction;
    }

    public static double nativeFall(final double javaVerticalSpeed) {
        return javaVerticalSpeed * NATIVE_FALL_DRAG;
    }

    public static float paddleForce(final int strokeTick) {
        return PADDLE_FORCE * (strokeTick % PADDLE_STROKE_TICKS == 0 ? PADDLE_STROKE_SPEED : PADDLE_SPEED);
    }

    public static boolean slow(final double javaSpeed, final float slip) {
        return javaSpeed < SLOW_SPEED * slip;
    }

    public static float landForwardForce(final float slip, final int strokeTick, final boolean slowTurn) {
        return slip * 2F * paddleForce(strokeTick) * (slowTurn ? slip : 1F);
    }

    public static float landTurnForce(final float slip, final int strokeTick, final boolean slow) {
        return slip * paddleForce(strokeTick) * (slow ? slip : 1F);
    }

    public static float landReverseForce(final float slip) {
        return NATIVE_LAND_REVERSE_FORCE * slip;
    }

    public static float landTurnRate(final float slip, final int strokeTick, final boolean slow) {
        return slip * TURN_SCALE * PADDLE_TORQUE * paddleForce(strokeTick) * (slow ? SLOW_TURN_BOOST : 1F);
    }
}
