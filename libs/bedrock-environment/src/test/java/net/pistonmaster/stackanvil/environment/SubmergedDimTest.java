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

package net.pistonmaster.stackanvil.environment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SubmergedDimTest {

    @Test
    void waterAtLightNineSettlesAtTheNativeFactor() {
        final var dim = new SubmergedDim();
        for (int tick = 0; tick < 200; tick++) dim.tick(true, false, BedrockLightmapMath.levels(false).at(9));
        // A gdb trace of the 1.26.60.5 client read 0.6364 at +0x41c and +0x420 at light 9.
        assertEquals(0.6364F, dim.factor(1F), 0.0001F);
    }

    @Test
    void surfacingRecoversTenPercentPerTick() {
        final var dim = new SubmergedDim();
        for (int tick = 0; tick < 200; tick++) dim.tick(true, false, BedrockLightmapMath.levels(false).at(11));
        dim.tick(false, false, 1F);
        // The client read 0.7037 settled at light 11, then 0.7333 and 0.76 on the next ticks above water.
        assertEquals(0.7333F, dim.factor(1F), 0.0001F);
        dim.tick(false, false, 1F);
        assertEquals(0.76F, dim.factor(1F), 0.0001F);
    }

    @Test
    void lavaAtLightZeroHalvesTheColor() {
        final var dim = new SubmergedDim();
        for (int tick = 0; tick < 200; tick++) dim.tick(true, false, BedrockLightmapMath.levels(false).at(0));
        // Inside lava the client read 0.5 and drew the lava fog (153, 26, 0) as (76, 13, 0).
        assertEquals(0.5F, dim.factor(1F), 0.0001F);
    }

    @Test
    void theEndNeverDims() {
        final var dim = new SubmergedDim();
        for (int tick = 0; tick < 50; tick++) dim.tick(true, true, 0F);
        assertEquals(1F, dim.factor(0.5F), 0F);
    }
}
