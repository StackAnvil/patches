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

package net.pistonmaster.stackanvil.oreui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreUiBoxTest {
    @Test
    void appliesBordersAndPaddingBeforeSnappingThePaintedContent() {
        final var bounds = new OreUiBox(.4F, .4F, 10.4F, 20.4F);
        final var insets = new OreUiBox.Insets(.4F, .4F, .4F, .4F);
        assertEquals(new OreUiBox(1F, 1F, 9F, 19F), bounds.content(insets, insets, true));
        final var raw = bounds.content(insets, insets, false);
        assertEquals(1.2F, raw.x()); assertEquals(1.2F, raw.y());
        assertEquals(8.799999F, raw.width()); assertEquals(18.8F, raw.height());
    }

    @Test
    void retainsTheSignedFractionWhenRoundingDimensions() {
        // Original 1.26.60.5 content-box controls. Rounding absolute edges gives a different width.
        assertEquals(new OreUiBox(-2F, -1F, 2F, 2F), new OreUiBox(-1.5F, -.5F, 1F, 1F).snapped());
    }

    @Test
    void snapsTheContentOriginBeforeAddingTheCachedTextBaseline() throws Exception {
        final var bounds = new OreUiBox(480F, 498.4F, 320F, 48F);
        final var border = new OreUiBox.Insets(2F, 2F, 2F, 2F);
        final var padding = new OreUiBox.Insets(20F, 20F, 8F, 8F);
        final var content = bounds.content(border, padding, true);
        final var metrics = new OreUiFont.VerticalMetrics(-.99F, .25F, 0F).line(20F, 24F);
        assertEquals(new OreUiBox(502F, 508F, 276F, 28F), content);
        assertEquals(527F, content.y() + metrics.baselineOffset());
        assertEquals(527.4F, bounds.content(border, padding, false).y() + metrics.baselineOffset());
    }
}
