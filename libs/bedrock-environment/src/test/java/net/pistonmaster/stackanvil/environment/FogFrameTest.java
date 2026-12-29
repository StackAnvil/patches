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

import static org.junit.jupiter.api.Assertions.*;

class FogFrameTest {
    private static final FogSetting WATER = new FogSetting(0, 0, 1, 0, 60);
    private static final FogTransition FADE_IN = new FogTransition(new FogSetting(0, 0, 1, 0, 0.01F), 0, 5, 0.6F, 30);

    @Test
    void airFogSnapsToItsFirstTargetThenMovesOnePercentPerFrame() {
        final var frame = new FogFrame();
        final var clear = new FogSetting(1, 1, 1, 0, 200);
        final var red = new FogSetting(1, 0, 0, 0, 100);
        assertEquals(clear, air(frame, clear));
        FogSetting result = clear;
        for (int i = 0; i < 100; i++) {
            result = air(frame, red);
        }
        // After 100 frames the remaining difference is 0.99^100 = 36.6% of the step.
        assertEquals(1F, result.red(), 0.00001F);
        assertEquals(0.36603F, result.green(), 0.0001F);
        assertEquals(136.603F, result.end(), 0.01F);
        // A frame that used Java fog makes the next target apply at once.
        frame.reset();
        assertEquals(clear, air(frame, clear));
    }

    @Test
    void enteringWaterShowsTheInitialFogThenFollowsTheTimedTransition() {
        final var frame = new FogFrame();
        air(frame, new FogSetting(1, 1, 1, 0, 200));
        // The first water frame snaps to the initial setting.
        assertEquals(0.01F, water(frame, 0.5F, 70).end(), 0.00001F);
        // The next frame moves by 1 - 0.3^0.5 from the 0.5 s mix (share 0.06) toward the 1 s mix (share 0.12).
        assertEquals(5.2373F, water(frame, 0.5F, 70).end(), 0.001F);
        // Leaving water ends the transition; re-entering restarts it at the initial setting.
        air(frame, new FogSetting(1, 1, 1, 0, 200));
        assertEquals(0.01F, water(frame, 0.5F, 70).end(), 0.00001F);
    }

    @Test
    void transitionEndsAtMaxSecondsAndWaterThenApproachesItsTarget() {
        final var frame = new FogFrame();
        water(frame, 0F, 70);
        FogSetting result = null;
        for (int i = 0; i < 31; i++) {
            result = water(frame, 1F, 70);
        }
        // The transition ended at 30 s; each later second keeps 30% of the remaining gap.
        final float gap = WATER.end() - result.end();
        final float next = water(frame, 1F, 70).end();
        assertEquals(gap * 0.3F, WATER.end() - next, 0.001F);
    }

    @Test
    void waterFogShortensWithDepthBelowTheEntrySurface() {
        assertEquals(1F, FogFrame.depthScale(0));
        assertEquals(0.6666667F, FogFrame.depthScale(20), 0.000001F);
        assertEquals(1F / 3F, FogFrame.depthScale(40));
        assertEquals(1F / 3F, FogFrame.depthScale(90));
        final var frame = new FogFrame();
        // Entering at y = 70.4 above sea level 63 takes 70.4 as the surface; y = 50.4 floors to 50, 20.4 blocks down.
        frame.advance(true, false, false, WATER, FogTransition.NONE, 0F, 70.4F, 63);
        final var deep = frame.advance(true, false, false, WATER, FogTransition.NONE, 100F, 50.4F, 63);
        assertEquals(60 * FogFrame.depthScale(20.4F), deep.end(), 0.001F);
        // Entering below sea level measures depth from sea level.
        final var ocean = new FogFrame();
        assertEquals(60 * FogFrame.depthScale(13), ocean.advance(true, false, false, WATER, FogTransition.NONE, 0F, 50.4F, 63).end(), 0.001F);
    }

    @Test
    void lavaAndPowderSnowTakeEachTargetAtOnce() {
        assertEquals(1F, FogFrame.rate(false, true, 0.016F));
        assertEquals(0.01F, FogFrame.rate(false, false, 0.016F));
        assertEquals(0F, FogFrame.rate(true, false, -1F));
        final var frame = new FogFrame();
        final var lava = new FogSetting(0.6F, 0.1F, 0, 0, 0.64F);
        frame.advance(false, true, false, lava, FogTransition.NONE, 0F, 70, 63);
        final var brighter = new FogSetting(0.8F, 0.2F, 0, 0, 2F);
        final var result = frame.advance(false, true, false, brighter, FogTransition.NONE, 0.016F, 70, 63);
        assertEquals(0.8F, result.red(), 0.000001F);
        assertEquals(2F, result.end(), 0.000001F);
    }

    @Test
    void transitionShareFollowsMinimumMidpointAndMaximum() {
        final var ocean = new FogTransition(FADE_IN.initial(), 0.25F, 5, 0.6F, 30);
        assertEquals(0.25F, ocean.share(0));
        assertEquals(0.3F, ocean.share(2.5F), 0.000001F);
        assertEquals(0.6F, ocean.share(5), 0.000001F);
        assertEquals(0.8F, ocean.share(17.5F), 0.000001F);
        assertEquals(0.5F, new FogTransition(FADE_IN.initial(), 0, 0, 0, 30).share(15));
        assertEquals(1F, new FogTransition(FADE_IN.initial(), 0, -1, 0, 30).share(15));
        assertEquals(1F, new FogTransition(FADE_IN.initial(), 0, 40, 0.5F, 30).share(15));
    }

    private static FogSetting air(final FogFrame frame, final FogSetting target) {
        return frame.advance(false, false, false, target, FogTransition.NONE, 0.016F, 70, 63);
    }

    private static FogSetting water(final FogFrame frame, final float seconds, final float cameraY) {
        return frame.advance(true, false, false, WATER, FADE_IN, seconds, cameraY, 63);
    }
}
