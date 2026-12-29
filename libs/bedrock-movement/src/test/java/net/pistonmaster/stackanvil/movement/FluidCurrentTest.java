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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class FluidCurrentTest {

    @Test
    void matchesNativeWaterAndLavaMotionBits() {
        final FluidCurrent current = new FluidCurrent();
        current.accumulate(0.3F, -0.8F, 0.52F);
        final MotionVector motion = new MotionVector(0.03F, -0.5F, -0.09F);
        assertBits(current.apply(motion, FluidCurrent.WATER_STRENGTH), 0x3D0C146B, 0xBF02DDDB, 0xBDA969DE);
        assertBits(current.apply(motion, FluidCurrent.LAVA_STRENGTH), 0x3CFE5C21, 0xBF00B777, 0xBDB497E9);
    }

    @Test
    void usesNativeNormalizationThresholdWithoutJavaSmallCurrentBoost() {
        final FluidCurrent current = new FluidCurrent();
        final MotionVector motion = new MotionVector(0.03F, -0.5F, -0.09F);
        current.accumulate(0.0001F, 0F, 0F);
        assertBits(current.apply(motion, FluidCurrent.WATER_STRENGTH), 0x3D343958, 0xBF000000, 0xBDB851EC);
        current.reset();
        current.accumulate(0.000099F, 0F, 0F);
        assertBits(current.apply(motion, FluidCurrent.WATER_STRENGTH), 0x3CF5C28F, 0xBF000000, 0xBDB851EC);
    }

    @Test
    void roundsEachAccumulationAndClearsThePreviousFrame() {
        final FluidCurrent current = new FluidCurrent();
        final MotionVector motion = new MotionVector(0F, -0F, 0F);
        current.accumulate(1F, 0F, 0F);
        current.accumulate(0.00000002F, 0F, 0F);
        current.accumulate(-1F, 0F, 0F);
        assertSame(motion, current.apply(motion, FluidCurrent.WATER_STRENGTH));
        current.accumulate(1F, 0F, 0F);
        assertBits(current.apply(motion, FluidCurrent.LAVA_STRENGTH), 0x3B656042, 0, 0);
        current.reset();
        assertSame(motion, current.apply(motion, FluidCurrent.WATER_STRENGTH));
    }

    private static void assertBits(final MotionVector actual, final int x, final int y, final int z) {
        assertEquals(x, Float.floatToRawIntBits(actual.x()));
        assertEquals(y, Float.floatToRawIntBits(actual.y()));
        assertEquals(z, Float.floatToRawIntBits(actual.z()));
    }

}
