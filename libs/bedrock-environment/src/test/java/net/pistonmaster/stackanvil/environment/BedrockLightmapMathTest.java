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

import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockLightmapMathTest {
    @Test
    void netherAddsItsNativeAmbientOffsetBeforeClamping() {
        final var overworld = BedrockLightmapMath.levels(false);
        final var nether = BedrockLightmapMath.levels(true);
        assertEquals(0F, overworld.at(0));
        assertEquals(0.1F, nether.at(0));
        assertEquals(0.6000001F, nether.at(12));
        assertEquals(1F, nether.at(15));
        for (int level = 0; level < 15; level++) assertTrue(nether.at(level) > overworld.at(level));
    }

    @Test
    void skyUsesIndependentWeatherChannelsAndANativeNightFloor() {
        assertEquals(1F, BedrockLightmapMath.skyFactor(0F, 0F, 0F));
        assertEquals(0.75F, BedrockLightmapMath.skyFactor(0F, 1F, 0F));
        assertEquals(0.578125F, BedrockLightmapMath.skyFactor(0F, 1F, 1F));
        assertEquals(0.2F, BedrockLightmapMath.skyFactor(0.5F, 1F, 1F));
        assertEquals(0.2F, BedrockLightmapMath.skyFactor(0.5F, 0F, 0F));
    }

    @Test
    void netherSkyContributionKeepsItsNativeWhiteColorAndFullFactor() {
        final var expected = new BedrockLightmapMath.Sky(new BedrockLightmapParameters.Color(1F, 1F, 1F, 1F), 1F);
        for (long time : new long[] {0L, 6000L, 12000L, 18000L}) {
            assertEquals(expected, BedrockLightmapMath.sky(true, time, 0F, 0F));
            assertEquals(expected, BedrockLightmapMath.sky(true, time, 1F, 1F));
        }
    }

    @Test
    void fractionalInputsMatchNativeFloatCosineReferenceVectors() {
        assertEquals(0.7268046736717224F, BedrockLightmapMath.skyFactor(0.125F, 0.73F, 0.47F), 0.0000001F);
        assertEquals(0.7414843440055847F, BedrockLightmapMath.skyFactor(0.16185066F, 0.81F, 0.3F), 0.0000001F);
        assertEquals(0.4152044653892517F, BedrockLightmapMath.skyFactor(0.234561F, 0.21F, 0.86F), 0.0000001F);
        assertEquals(0.18035398423671722F, BedrockLightmapMath.darknessPulse(13L, 0.4F, 0.73F), 0.0000001F);
        assertEquals(0.056559834629297256F, BedrockLightmapMath.darknessPulse(11137L, 0.87F, 0.42F), 0.0000001F);
    }

    @Test
    void sunriseAlphaAppearsOnlyAroundTheHorizon() {
        assertEquals(0F, BedrockLightmapMath.sunrise(0F).alpha());
        assertEquals(0F, BedrockLightmapMath.sunrise(0.5F).alpha());
        final var horizon = BedrockLightmapMath.sunrise(0.25F);
        assertEquals(0.85F, horizon.red(), 0.0001F);
        assertEquals(0.375F, horizon.green(), 0.0001F);
        assertEquals(0.2F, horizon.blue());
        assertEquals(1F, horizon.alpha(), 0.0001F);
    }

    @Test
    void dayAngleWrapsAndRepeatsWithoutUsingJavaEnvironmentAttributes() {
        for (int time = 0; time < 24000; time += 137) {
            assertEquals(BedrockLightmapMath.overworldAngle(time, 1F), BedrockLightmapMath.overworldAngle(time + 24000L, 1F));
            assertTrue(BedrockLightmapMath.overworldAngle(time, 1F) >= 0F);
            assertTrue(BedrockLightmapMath.overworldAngle(time, 1F) <= 1F);
        }
        assertEquals(0F, BedrockLightmapMath.overworldAngle(6000L, 0F));
        assertEquals(0.5F, BedrockLightmapMath.overworldAngle(18000L, 0F), 0.0001F);
    }

    @Test
    void effectsKeepNativeInfiniteDurationAndWorldClockSemantics() {
        assertEquals(1F, BedrockLightmapMath.nightVision(-1));
        assertEquals(1F, BedrockLightmapMath.nightVision(201));
        assertEquals(0.7F, BedrockLightmapMath.nightVision(1));
        assertEquals(0.45F, BedrockLightmapMath.darknessPulse(0L, 0F, 1F));
        assertEquals(0F, BedrockLightmapMath.darknessPulse(40L, 0F, 1F));
        assertEquals(0F, BedrockLightmapMath.darknessPulse(0L, 0F, 0F));
    }

    @Test
    void endDarknessPulseUsesTheSmallerNativeEndScale() {
        assertEquals(0.2F, BedrockLightmapMath.darknessPulse(0L, 0F, 1F, true));
        assertEquals(0.45F, BedrockLightmapMath.darknessPulse(0L, 0F, 1F, false));
        assertEquals(0F, BedrockLightmapMath.darknessPulse(40L, 0F, 1F, true));
    }

    @Test
    void nightVisionNormalizesLavaFogDespiteItsZeroBlueChannel() {
        // Native draws (76, 13, 0) lava fog as (255, 43, 0) with full night vision.
        final var full = new Vector4f(76F / 255F, 13F / 255F, 0F, 1F);
        BedrockLightmapMath.lavaNightVision(full, 1F);
        assertEquals(255, (int) (full.x * 255F + 0.0001F));
        assertEquals(43, (int) (full.y * 255F));
        assertEquals(0F, full.z);
        assertEquals(1F, full.w);
        final var flicker = new Vector4f(0.4F, 0.1F, 0F, 1F);
        BedrockLightmapMath.lavaNightVision(flicker, 0.5F);
        assertEquals(0.7F, flicker.x, 0.00001F);
        assertEquals(0.175F, flicker.y, 0.00001F);
        final var black = new Vector4f(0F, 0F, 0F, 1F);
        BedrockLightmapMath.lavaNightVision(black, 1F);
        assertEquals(new Vector4f(0F, 0F, 0F, 1F), black);
    }
}
