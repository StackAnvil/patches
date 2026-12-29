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

package net.pistonmaster.stackanvil.skins;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

final class SkinFramesTest {
    @Test
    void extractsHorizontalFramesInTextureByteOrder() {
        final var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(1, 0, 0xFF123456);
        final var frames = new SkinFrames(image, 1, 1, 2, false, () -> 0);
        assertArrayEquals(new int[]{0xFF563412}, SkinImages.abgrPixels(frames.frame(1)));
        assertThrows(IllegalArgumentException.class, () -> new SkinFrames(image, 1, 1, 3, false, () -> 0));
    }

    @Test
    void rescalesHorizontalMeshCoordinates() {
        final var layout = SkinGeometry.layout(new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB), 64, 32, 2, 1);
        assertEquals(32, layout.frameWidth());
        assertEquals(1F, layout.u(.5F));
    }
}
