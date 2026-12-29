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

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreUiThemeTest {
    @Test
    void theFormThemeFollowsTheGameplayMenusAndColorModeCascade() throws Exception {
        Assumptions.assumeTrue(OreUiAssets.class.getResource("/assets/viafabricplus-bedrock/builtin_oreui.zip.xz") != null);
        final var assets = OreUiAssets.bundled();
        final var theme = OreUiTheme.of(assets.themes().toArray(String[]::new));

        final var plain = theme.values("");
        assertEquals("hbui/assets/container_default-975442d3d34584ba02bf.png", plain.image("panelBorderImageSource"));
        assertEquals(0xFF353535, plain.color("typographyColor", 0));
        assertEquals(0x66000000, plain.color("containerLayoutBackgroundColor", 0));

        final var modal = theme.values("modalForm");
        assertEquals("hbui/assets/neutral-elevated-control-panel-959f59be1463847c54aa.png", modal.image("panelBorderImageSource"));
        assertArrayEquals(new int[] {4, 4, 6, 4}, modal.slice("panelBorderImageSlice"));
        assertArrayEquals(new float[] {4, 4, 6, 4}, modal.lengths("panelBorderImageWidth"));
        assertEquals(2F, modal.length("panelPaddingLeft", -1));
        assertEquals(0xFFFFFFFF, modal.color("typographyColor", 0));
        assertEquals(12F, modal.length("formButtonPaddingLeft", -1));
        // Every image the form theme names ships in the bundle.
        for (final String mode : new String[] {"", "modalForm", "dark"}) {
            assertTrue(assets.images().contains(theme.values(mode).image("panelBorderImageSource")), mode);
        }
    }

    @Test
    void laterSheetsAndInnerClassesWinAndVariablesResolve() {
        final var theme = OreUiTheme.of(".menus{--b:#fff}.menus .x{--c:2rem}@keyframes k{0%{--a:1px}}",
            ".gameplay{--a:1rem;--b:#000;--d:var(--a)} .gameplay .x{--c:1.2rem}");
        final var values = theme.values("x");
        assertEquals(5F, values.length("a", -1));
        assertEquals(0xFFFFFFFF, values.color("b", 0));
        assertEquals(6F, values.length("c", -1));
        assertEquals(5F, values.length("d", -1));
        assertEquals(1F, OreUiTheme.parseLength("2px", -1));
        // Pack-defined data-driven style ids are not bundled and add nothing.
        assertEquals(theme.values("").raw("c"), theme.values("minecraft:x").raw("c"));
    }
}
