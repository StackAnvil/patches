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

public final class RidingPhysics {
    private RidingPhysics() {}

    public record RidingJump(int ticks, float scale, boolean released, int power) {}

    public static RidingJump stepRidingJump(final int ticks, final float scale, final boolean wasJumping, final boolean jumping) {
        int nextTicks = ticks;
        float nextScale = scale;
        if (nextTicks < 0 && ++nextTicks == 0) nextScale = 0F;
        if (wasJumping && !jumping) {
            return new RidingJump(-10, nextScale, true, (int) Math.floor(nextScale * 100F));
        }
        if (wasJumping) {
            nextTicks++;
            nextScale = nextTicks < 10 ? nextTicks * 0.1F : 0.8F + 2F / (nextTicks - 9) * 0.1F;
        }
        return new RidingJump(nextTicks, nextScale, false, -1);
    }

    public static float easeYaw(final float horseYaw, final float riderYaw) {
        final float difference = wrapDegrees(riderYaw - horseYaw);
        final float rate = Math.max((45F - Math.min(Math.abs(difference), 45F)) / 90F, 0.18F) * 0.7F;
        return wrapDegrees(difference * rate + horseYaw);
    }

    private static float wrapDegrees(final float degrees) {
        float wrapped = (degrees + 180F) % 360F;
        if (wrapped < 0F) wrapped += 360F;
        return wrapped - 180F;
    }
}
