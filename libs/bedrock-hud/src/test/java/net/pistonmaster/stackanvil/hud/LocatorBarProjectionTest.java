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

package net.pistonmaster.stackanvil.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocatorBarProjectionTest {
    @Test
    void iconExtentPreservesNativeZeroAndReversedQuads() {
        assertEquals(4.5F, LocatorBarProjection.iconExtent(0.5F, 5));
        assertEquals(7F, LocatorBarProjection.iconExtent(1, 5));
        assertEquals(12F, LocatorBarProjection.iconExtent(2, 5));
        assertEquals(17F, LocatorBarProjection.iconExtent(3, 5));
        assertEquals(2F, LocatorBarProjection.iconExtent(0, 5));
        assertEquals(1F, LocatorBarProjection.iconExtent(-0.2F, 5));
        assertEquals(0F, LocatorBarProjection.iconExtent(-0.4F, 5));
        assertEquals(-3F, LocatorBarProjection.iconExtent(-1, 5));
    }

    @Test
    void iconExtentAddsBarHeightAboveThree() {
        assertEquals(10F, LocatorBarProjection.iconExtent(1, 8));
        assertEquals(5F, LocatorBarProjection.iconExtent(1, 2));
    }

    @Test
    void spectatorBarSpreadsMarkersOverTheNarrowerPanel() {
        final float sine = (float) Math.sin(Math.toRadians(30));
        final float cosine = (float) Math.cos(Math.toRadians(30));
        assertEquals(182F, LocatorBarProjection.barWidth(false));
        assertEquals(41.5F, LocatorBarProjection.project(-sine, 0, cosine, 0, 1, 0,
                LocatorBarProjection.barWidth(true), 5, 7, 70).offset(), 0.0001F);
    }

    @Test
    void texturePathsMustFitTheNativePathBuffer() {
        assertTrue(LocatorBarProjection.drawableTexture("a".repeat(1023)));
        assertFalse(LocatorBarProjection.drawableTexture("a".repeat(1024)));
        assertFalse(LocatorBarProjection.drawableTexture("\u00e9".repeat(512)));
        assertFalse(LocatorBarProjection.drawableTexture(""));
    }

    @Test
    void headingWrapAndRangeFollowTheNativeBar() {
        final double sine = Math.sin(Math.toRadians(30)) * 40;
        final double cosine = Math.cos(Math.toRadians(30)) * 40;
        assertEquals(42F, LocatorBarProjection.project(-sine, 0, cosine, 0, 1, 0, 182, 5, 7, 70).offset(), 0.0001F);
        assertEquals(-42F, LocatorBarProjection.project(sine, 0, cosine, 0, 1, 0, 182, 5, 7, 70).offset(), 0.0001F);
        assertEquals(0F, LocatorBarProjection.project(0, 0, -40, 0, -1, 0, 182, 5, 7, 70).offset(), 0.0001F);
        assertNull(LocatorBarProjection.project(-40, 0, 0, 0, 1, 0, 182, 5, 7, 70));
        assertNull(LocatorBarProjection.project(0, 0, -40, 0, 1, 0, 182, 5, 7, 70));
        assertNull(LocatorBarProjection.project(Double.NaN, 0, 40, 0, 1, 0, 182, 5, 7, 70));
    }

    @Test
    void iconWidthAndCameraFovChangeTheNativeProjection() {
        final double sine = Math.sin(Math.toRadians(30)) * 40;
        final double cosine = Math.cos(Math.toRadians(30)) * 40;
        assertEquals(40.75F, LocatorBarProjection.project(-sine, 0, cosine, 0, 1, 0, 182, 5, 12, 70).offset(), 0.0001F);
        assertEquals(1, LocatorBarProjection.project(0, 22, 40, 0, 1, 0, 182, 5, 7, 60).arrow());
        assertEquals(0, LocatorBarProjection.project(0, 22, 40, 0, 1, 0, 182, 5, 7, 90).arrow());
        assertNull(LocatorBarProjection.project(0, 0, 40, -0.9063078F, 0.42261827F, 0, 182, 5, 7, 70));
    }

    @Test
    void heightDirectionAccountsForCameraPitchAndHorizontalDistance() {
        assertEquals(0, LocatorBarProjection.project(0, 10, 40, 0, 1, 0, 182, 5, 7, 70).arrow());
        assertEquals(1, LocatorBarProjection.project(0, 40, 40, 0, 1, 0, 182, 5, 7, 70).arrow());
        assertEquals(-1, LocatorBarProjection.project(0, -40, 40, 0, 1, 0, 182, 5, 7, 70).arrow());
        assertEquals(0, LocatorBarProjection.project(0, 40, 40, 0, 1, -45, 182, 5, 7, 70).arrow());
        assertEquals(1, LocatorBarProjection.project(0, 0, 40, 0, 1, 45, 182, 5, 7, 70).arrow());
        assertEquals(0, LocatorBarProjection.project(0, 10, 80, 0, 1, 0, 182, 5, 7, 70).arrow());
    }
    @Test
    void verticallyAlignedMarkersUseTheNativeFallbackBearing() {
        assertNull(LocatorBarProjection.project(0, 40, 0, 0, 1, 0, 182, 5, 7, 70));
        assertEquals(0F, LocatorBarProjection.project(0, 40, 0, 1, 0, 0, 182, 5, 7, 70).offset());
        assertNull(LocatorBarProjection.project(0, 0, 0, 0, 1, 0, 182, 5, 7, 70));
        assertEquals(0F, LocatorBarProjection.project(0, 0, 0, 1, 0, 0, 182, 5, 7, 70).offset());
    }

    @Test
    void nearCoincidentMarkersApplyTheNativeDirectionCutoff() {
        assertNull(LocatorBarProjection.project(0, 0, .00001, 0, 1, 0, 182, 5, 7, 70));
        assertEquals(0F, LocatorBarProjection.project(0, 0, .0001, 0, 1, 0, 182, 5, 7, 70).offset());
    }

    @Test
    void roundedBearingRetainsTheNativeBoundaryMarker() {
        assertNotNull(LocatorBarProjection.project(-34.641016F, 0, 20F, 0, 1, 0, 182, 5, 7, 70));
    }

    @Test
    void controlAlphaMultipliesTheMarkerColor() {
        assertEquals(-1, LocatorBarProjection.alpha(-1, 1F));
        assertEquals(0x8000FF00, LocatorBarProjection.alpha(0xFF00FF00, 0.5F));
        assertEquals(0x0000FF00, LocatorBarProjection.alpha(0xFF00FF00, 0F));
    }

}
