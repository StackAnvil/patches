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
package net.pistonmaster.stackanvil.maps;

import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.*;

final class MapPixelsTest {
    @Test
    void preservesTheFractionalTaigaGrassTintUntilAfterShading() {
        final int[] pixels = new int[128 * 128];
        final var grass = MapPixels.Vegetation.GRASS;
        final int color = grass.color(0.25F, 0.8F);
        MapPixels.paintSurfaces(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, surfaces) -> {
            if (x != 0 || z < -1 || z > 2) return Float.NaN;
            surfaces.vegetation(0, grass, (color >> 16) * 5, (color >> 8 & 255) * 5, (color & 255) * 5);
            return z == -1 ? 116 : z == 2 ? 119 : 121;
        });
        assertEquals(0xFF82B585, pixels[64 * 128 + 64]);
        assertEquals(0xFF719C73, pixels[65 * 128 + 64]);
        assertEquals(0xFF5C7F5E, pixels[66 * 128 + 64]);
    }

    @Test
    void shadesBlendedWaterAfterAveragingDepthAcrossThePixel() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paintSurfaces(1, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, surfaces) -> {
            if (x != 0 || z < 0 || z > 4) return Float.NaN;
            // Eight roofed forest tints and one river tint. The first pixel averages 4.75 blocks below.
            for (int i = 0; i < 4; i++) {
                surfaces.water(i, 472, 996, 1927, z == 4 ? 9 : i == 0 ? 1 : 6);
            }
            return 119;
        });
        assertEquals(0xFFD63917, pixels[64 * 128 + 64]);
        assertEquals(0xFFB83114, pixels[65 * 128 + 64]);
        assertEquals(0xFF972810, pixels[66 * 128 + 64]);
    }

    @Test
    void paintsElementShadesBeforeRoundingToMapBytes() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -1 || z > 2) return Float.NaN;
            colors[0] = MapPixels.color(z < 0 ? "gold_block" : "element_1");
            if (colors[0] == MapPixels.UNKNOWN) return Float.NaN;
            return z < 0 ? 118 : z == 2 ? 120 : 122;
        });
        assertEquals(0xFF44B27A, pixels[64 * 128 + 64]);
        assertEquals(0xFF3B9A69, pixels[65 * 128 + 64]);
        assertEquals(0xFF307E56, pixels[66 * 128 + 64]);
    }

    @Test
    void paintsWoodAndStoneAcrossAChangeInElevation() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -1 || z > 1) return Float.NaN;
            colors[0] = MapPixels.color(z == 0 ? "acacia_planks" : "andesite");
            return z == 0 ? 119 : 117;
        });
        assertEquals(0xFF337FD8, pixels[64 * 128 + 64]);
        assertEquals(0xFF4F4F4F, pixels[65 * 128 + 64]);
    }

    @Test
    void shadesDeadCoralFansAcrossAChangeInElevation() {
        final String[] fans = {"dead_brain_coral_fan", "dead_bubble_coral_fan", "dead_fire_coral_fan",
                "dead_horn_coral_fan", "dead_tube_coral_fan"};
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x < 0 || x >= fans.length || z < -1 || z > 2) return Float.NaN;
            colors[0] = MapPixels.color(fans[x]);
            return z < 0 ? 116 : z == 2 ? 119 : 121;
        });
        for (int x = 0; x < fans.length; x++) {
            assertEquals(0xFF4C4C4C, pixels[64 * 128 + 64 + x], fans[x]);
            assertEquals(0xFF414141, pixels[65 * 128 + 64 + x], fans[x]);
            assertEquals(0xFF353535, pixels[66 * 128 + 64 + x], fans[x]);
        }
    }

    @Test
    void barriersAndActivatorRailsLeaveTheStoneFloorAtItsOriginalShade() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -1 || z > 1) return Float.NaN;
            final int top = MapPixels.color(z < 0 ? "stone" : z == 0 ? "barrier" : "activator_rail");
            colors[0] = top == MapPixels.TRANSPARENT ? MapPixels.color("stone") : top;
            return z < 0 || top == MapPixels.TRANSPARENT ? 121 : 122;
        });
        assertEquals(0xFF606060, pixels[64 * 128 + 64]);
        assertEquals(0xFF606060, pixels[65 * 128 + 64]);
    }

    @Test
    void woolSlabsRevealTheFloorButPowderRaisesTheMapSurface() {
        // Bedrock 1.26.70.3, two adjacent samples on a diamond floor at Y 121.
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 1 && x != 3 || z < -1 || z > 2) return Float.NaN;
            final int top = MapPixels.color(x == 1 ? "blue_wool_slab" : "yellow_concrete_powder");
            if (z == -1 || z == 2 || top == MapPixels.TRANSPARENT) {
                colors[0] = MapPixels.color("diamond_block");
                return 121;
            }
            colors[0] = top;
            return 122;
        });
        final int slab = 64 * 128 + 65;
        assertEquals(0xFFB7BC4F, pixels[slab]);
        assertEquals(0xFF33E5E5, pixels[slab + 2]);
        assertEquals(0xFF2CC5C5, pixels[slab + 2 + 128]);
        assertEquals(0xFFB7BC4F, pixels[slab + 2 + 256]);
    }

    @Test
    void paintsACandleButLooksThroughTheSameCandleOnCake() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -1 || z > 1) return Float.NaN;
            final int cover = MapPixels.color(z == 0 ? "red_candle" : "red_candle_cake");
            colors[0] = cover == MapPixels.TRANSPARENT ? MapPixels.color("granite") : cover;
            return cover == MapPixels.TRANSPARENT ? 118 : 120;
        });
        assertEquals(0xFF333399, pixels[64 * 128 + 64]);
        assertEquals(0xFF364C6A, pixels[65 * 128 + 64]);
    }

    @Test
    void paintsWheatAndDryGrassAcrossAChangeInElevation() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -1 || z > 1) return Float.NaN;
            colors[0] = MapPixels.color(z == 0 ? "wheat" : "short_dry_grass");
            return z == 0 ? 119 : 117;
        });
        assertEquals(0xFF33E5E5, pixels[64 * 128 + 64]);
        assertEquals(0xFF00B4B4, pixels[65 * 128 + 64]);
    }

    @Test
    void shadesBothAzaleaLeafVariantsBySurfaceHeight() {
        for (final String leaves : new String[]{"azalea_leaves", "azalea_leaves_flowered"}) {
            final int[] pixels = new int[128 * 128];
            MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
                if (x != 0 || z < -1 || z > 2) return Float.NaN;
                colors[0] = MapPixels.color(leaves);
                return z == -1 ? 115 : z == 2 ? 117 : 119;
            });
            assertEquals(0xFF007C00, pixels[64 * 128 + 64]);
            assertEquals(0xFF006A00, pixels[65 * 128 + 64]);
            assertEquals(0xFF005700, pixels[66 * 128 + 64]);
        }
    }

    @Test
    void paintsTheDominantLeafTintAcrossZoomedTerrain() {
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(1, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 0 || z < -2 || z > 2) return Float.NaN;
            colors[0] = MapPixels.color("birch_leaves");
            colors[1] = colors[2] = colors[3] = MapPixels.color("spruce_leaves");
            return z == 2 ? 118 : 122;
        });
        assertEquals(0xFF2D472D, pixels[64 * 128 + 64]);
        assertEquals(0xFF253A25, pixels[65 * 128 + 64]);
    }

    @Test
    void paintsFlatRisingAndFallingSandAlongTheShore() {
        // Bedrock 1.26.70.3, seed 42, X 54 and Z 37 through 40.
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 54 || z < 37 || z > 40) return Float.NaN;
            colors[0] = MapPixels.color("sand");
            if (colors[0] == MapPixels.UNKNOWN) return Float.NaN;
            return z == 39 ? 65 : 64;
        });
        final int start = (38 + 64) * 128 + 54 + 64;
        assertEquals(0xFF8CC9D5, pixels[start]);
        assertEquals(0xFFA3E9F7, pixels[start + 128]);
        assertEquals(0xFF73A4AE, pixels[start + 256]);
    }

    @Test
    void paintsSeagrassAtTheSurfaceBesideIce() {
        // Bedrock 1.26.70.3, X 61 and Z 28 through 29. Both surfaces are at sea level.
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 61 || z < 28 || z > 29) return Float.NaN;
            colors[0] = MapPixels.color(z == 28 ? "ice" : "seagrass");
            return colors[0] == MapPixels.UNKNOWN ? Float.NaN : 62;
        });
        final int ice = (28 + 64) * 128 + 61 + 64;
        assertEquals(0xFFDC8A8A, pixels[ice]);
        assertEquals(0xFFDC3737, pixels[ice + 128]);
    }

    @Test
    void distinguishesCrimsonDoorsFromTrapdoorsOnRaisedAndLevelMapPixels() {
        // Bedrock 1.26.70.3 atlas pairs at (26, -23) and (-24, -20).
        final int[] pixels = new int[128 * 128];
        MapPixels.paint(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, colors) -> {
            if (x != 26 && x != -24) return Float.NaN;
            final int offset = z + (x == 26 ? 23 : 20);
            if (offset < -1 || offset > 1) return Float.NaN;
            if (offset == -1) return x == 26 ? 68 : 71;
            colors[0] = MapPixels.color(x == 26 ? "crimson_door" : "crimson_trapdoor");
            return colors[0] == MapPixels.UNKNOWN ? Float.NaN : 123;
        });
        final int door = (64 - 23) * 128 + 64 + 26;
        final int trapdoor = (64 - 20) * 128 + 64 - 24;
        assertEquals(0xFF613F94, pixels[door]);
        assertEquals(0xFF53367F, pixels[door + 128]);
        assertEquals(0xFF000270, pixels[trapdoor]);
        assertEquals(0xFF000160, pixels[trapdoor + 128]);
    }

    @Test
    void shadesAcrossAMissingChunkWithoutFillingTheGapOrCarryingHeightAcrossColumns() {
        final int[] pixels = new int[128 * 128];
        final var changed = MapPixels.paintSurfaces(0, 0, 0, 0, 0, pixels, new BitSet(), (x, z, step, samples) -> {
            if (x < 0 || x > 3) return Float.NaN;
            samples.solid(0, 0xFFFFFF);
            if (z == -1 && x != 2) return x == 0 ? 63 : 67;
            if (z == 16) return x == 2 ? 80 : 65;
            return x == 3 ? Float.NaN : samples.missingChunk();
        });
        final int south = 80 * 128 + 64;
        assertFalse(changed.get(south - 128));
        assertEquals(0, pixels[south - 128]);
        assertEquals(0xFFFFFFFF, pixels[south]);
        assertEquals(0xFFB4B4B4, pixels[south + 1]);
        assertEquals(0xFFDCDCDC, pixels[south + 2]);
        assertEquals(0xFFDCDCDC, pixels[south + 3]);
    }

    @Test
    void keepsServerPixelsAndSkipsMissingTerrain() {
        final int[] pixels = new int[128 * 128];
        final BitSet sent = new BitSet();
        sent.set(64 * 128 + 64);
        final var changed = MapPixels.paint(0, 0, 0, 0, 0, pixels, sent, (x, z, step, colors) -> {
            colors[0] = 0xFFFFFF;
            return x == 0 ? 10 : Float.NaN;
        });
        assertFalse(changed.get(64 * 128 + 64));
        assertTrue(changed.get(65 * 128 + 64));
        assertFalse(changed.get(65 * 128 + 65));
        assertNull(MapIcons.region(16));
        assertEquals("textures/map/village_desert", MapIcons.region(17).path());
    }
}
