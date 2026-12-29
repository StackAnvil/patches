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
package net.pistonmaster.stackanvil.fonts;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FontMetricsTest {

    @Test
    void includesTheLeftBearingAndPreservesAnEarlierAtlas() {
        var page = new BufferedImage(128, 8, BufferedImage.TYPE_INT_ARGB);
        page.setRGB(3, 5, 0xFFFFFFFF);
        short[] advances = new short[65536];
        var rows = List.of("ABCDEFGHIJKLMNOP");
        FontMetrics.measure(advances, page, rows, 8);
        page.setRGB(7, 5, 0xFFFFFFFF);
        FontMetrics.measure(advances, page, rows, 8);
        assertEquals(5, advances['A']);
    }
}
