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

import net.pistonmaster.stackanvil.biomes.VegetationColor;

import java.util.BitSet;
import java.util.function.IntToLongFunction;

public final class MapPixels {

    private MapPixels() {
    }

    public static final int SIDE = 128;
    public static final int UNKNOWN = -1;
    public static final int TRANSPARENT = -2;
    public interface Terrain {
        /** Fill the first step squared colors and return the height, or NaN for missing terrain. */
        float sample(int x, int z, int step, int[] colors);
    }

    public interface SurfaceTerrain {
        /** Supply step squared columns and return the height, NaN for an unknown surface, or {@link Surfaces#missingChunk()} for an unloaded chunk. */
        float sample(int x, int z, int step, Surfaces surfaces);
    }

    public enum Vegetation {
        GRASS(8, 5, 1F, VegetationColor.GRASS),
        FOLIAGE(4, 8, 138F / 255, VegetationColor.FOLIAGE),
        VINE(4, 8, 170F / 255, VegetationColor.FOLIAGE);

        private final int radius;
        private final int count;
        private final float base;
        private final VegetationColor tint;

        Vegetation(final int radius, final int count, final float base, final VegetationColor tint) {
            this.radius = radius;
            this.count = count;
            this.base = base;
            this.tint = tint;
        }

        public int radius() {
            return this.radius;
        }

        /** Grass uses the center and corners. Foliage uses the eight surrounding cells. */
        public boolean samples(final int dx, final int dz) {
            if (dx != 0 && Math.abs(dx) != this.radius || dz != 0 && Math.abs(dz) != this.radius) return false;
            return this == GRASS ? Math.abs(dx) == Math.abs(dz) : dx != 0 || dz != 0;
        }

        /** Compute the biome tint before the map averages neighboring colors. */
        public int color(final float temperature, final float downfall) {
            return this.tint.color(temperature, downfall);
        }

        private int shade(final long sums, final int shade) {
            final float scale = 1F / (this.count * 255);
            int result = 0;
            for (int i = 0; i < 3; i++) {
                final int sum = (int) (sums >> (24 - i * 12) & 4095);
                result |= (int) (sum * scale * this.base * (shade / 255F) * 255) << (i * 8);
            }
            return result;
        }
    }

    /** Reused for one pixel at a time. Keep each biome tint sum in a separate 12-bit channel. */
    public static final class Surfaces {
        private static final long WATER = 1L << 36;
        private static final long GRASS = 2L << 36;
        private static final long FOLIAGE = 3L << 36;
        private static final long VINE = 4L << 36;
        private static final long KIND_MASK = 7L << 36;
        private final long[] colors = new long[256];
        private final IntToLongFunction sample = i -> this.colors[i];
        private int depth;
        private boolean incomplete;
        private boolean missingChunk;

        private Surfaces() {
        }

        /** Skip this pixel without replacing the last sampled height in its column. */
        public float missingChunk() {
            this.missingChunk = true;
            return Float.NaN;
        }

        /** Keep the elevation for shading the next row without uploading an unresolved color. */
        public void heightOnly() {
            this.incomplete = true;
        }

        public void solid(final int index, final int color) {
            this.colors[index] = color & 0xFFFFFF;
        }

        public void vegetation(final int index, final Vegetation type, final int redSum, final int greenSum, final int blueSum) {
            final long kind = switch (type) {
                case GRASS -> GRASS;
                case FOLIAGE -> FOLIAGE;
                case VINE -> VINE;
            };
            this.colors[index] = kind | (long) redSum << 24 | (long) greenSum << 12 | blueSum;
        }

        public void water(final int index, final int redSum, final int greenSum, final int blueSum, final int blocksBelow) {
            this.colors[index] = WATER | (long) redSum << 24 | (long) greenSum << 12 | blueSum;
            this.depth += blocksBelow;
        }

        private int shade(final int count, final float slope, final int parity) {
            final long color = dominant(count, this.sample);
            final long kind = color & KIND_MASK;
            if (kind != WATER) {
                final int shade = slope > 0.6F ? 255 : slope < -0.6F ? 180 : 220;
                if (kind == GRASS) return Vegetation.GRASS.shade(color, shade);
                if (kind == FOLIAGE) return Vegetation.FOLIAGE.shade(color, shade);
                if (kind == VINE) return Vegetation.VINE.shade(color, shade);
                return shadeColor((int) color, shade);
            }

            // Bedrock truncates the average depth, then compares the checkerboard bias at float precision.
            final float level = (this.depth / count) * 0.1F + parity * 0.2F;
            final int shade = level < 0.5F ? 255 : level > 0.9F ? 180 : 220;
            // Tint the water base (#7184FF) before quantizing the shaded channels into map bytes.
            final int red = (int) (color >> 24 & 4095) * 113 * shade / (9 * 255 * 255);
            final int green = (int) (color >> 12 & 4095) * 132 * shade / (9 * 255 * 255);
            final int blue = (int) (color & 4095) * shade / (9 * 255);
            return red | green << 8 | blue << 16;
        }
    }

    public static BitSet paint(final int scale, final int originX, final int originZ, final double playerX, final double playerZ,
                               final int[] pixels, final BitSet sent, final Terrain terrain) {
        final int[] colors = new int[256];
        return paintSurfaces(scale, originX, originZ, playerX, playerZ, pixels, sent, (x, z, step, surfaces) -> {
            final float height = terrain.sample(x, z, step, colors);
            for (int i = 0; i < step * step; i++) surfaces.solid(i, colors[i]);
            return height;
        });
    }

    public static BitSet paintSurfaces(final int scale, final int originX, final int originZ, final double playerX, final double playerZ,
                                       final int[] pixels, final BitSet sent, final SurfaceTerrain terrain) {
        final BitSet changed = new BitSet();
        if (scale < 0 || scale > 4 || pixels.length != SIDE * SIDE) return changed;
        final Surfaces samples = new Surfaces();
        final int step = 1 << scale;
        final long dx = (long) Math.floor(playerX) - originX;
        final long dz = (long) Math.floor(playerZ) - originZ;
        final int halfWidth = SIDE / 2 * step;
        if (dx < -halfWidth || dx > halfWidth || dz < -halfWidth || dz > halfWidth) {
            return changed;
        }

        final int centerX = SIDE / 2 + (int) dx / step;
        final int centerZ = SIDE / 2 + (int) dz / step;
        final int radius = SIDE / step;
        for (int x = Math.max(0, centerX - radius + 1); x < Math.min(SIDE, centerX + radius); x++) {
            float previous = Float.NaN;
            for (int z = Math.max(-1, centerZ - radius - 1); z < Math.min(SIDE, centerZ + radius); z++) {
                final int index = z * SIDE + x;
                if (z >= 0 && (sent.get(index) || pixels[index] != 0 && pixels[index] != 0xFF000000)) {
                    continue;
                }

                final int worldX = (originX / step + x - SIDE / 2) * step;
                final int worldZ = (originZ / step + z - SIDE / 2) * step;
                samples.depth = 0;
                samples.incomplete = false;
                samples.missingChunk = false;
                final float height = terrain.sample(worldX, worldZ, step, samples);
                if (Float.isNaN(height)) {
                    if (!samples.missingChunk) previous = Float.NaN;
                    continue;
                }

                final int parity = (x + z) & 1;
                final int distance = (x - centerX) * (x - centerX) + (z - centerZ) * (z - centerZ);
                final float slope = (height - previous) * 4F / (step + 4) + (parity - 0.5F) * 0.4F;
                previous = height;
                // The row north of the texture contributes height only.
                if (samples.incomplete || z < 0 || distance >= radius * radius || distance > (radius - 2) * (radius - 2) && parity == 0) {
                    continue;
                }

                pixels[index] = 0xFF000000 | samples.shade(step * step, slope, parity);
                changed.set(index);
            }
        }
        return changed;
    }

    private static int shadeColor(final int color, final int shade) {
        if (shade == 255) return color;
        // Bedrock shades the original element and leaf colors before converting channels to bytes.
        // Scaling their bright map bytes loses precision. Use the measured level and dark shades.
        return switch (color) {
            case 0x345234 -> shade == 220 ? 0x2D472D : 0x253A25;
            case 0x44B27A -> shade == 220 ? 0x3B9A69 : 0x307E56;
            case 0x54C6F9 -> shade == 220 ? 0x48ABD7 : 0x3B8CB0;
            case 0x8487BA -> shade == 220 ? 0x7274A0 : 0x5D5F83;
            case 0x8CAAB2 -> shade == 220 ? 0x79939A : 0x63787E;
            case 0xC1A533 -> shade == 220 ? 0xA78E2C : 0x887524;
            case 0xCC4C7F -> shade == 220 ? 0xB0426E : 0x90365A;
            case 0xE29EEF -> shade == 220 ? 0xC388CE : 0xA06FA9;
            case 0xE57C56 -> shade == 220 ? 0xC66B4A : 0xA2583D;
            case 0xFC7CCE -> shade == 220 ? 0xD96BB2 : 0xB25891;
            default -> (color & 255) * shade / 255
                    | (color >> 8 & 255) * shade / 255 << 8 | (color >> 16 & 255) * shade / 255 << 16;
        };
    }

    public static int dominantColor(final int[] samples, final int count) {
        return (int) dominant(count, i -> samples[i]);
    }

    private static long dominant(final int count, final IntToLongFunction samples) {
        int best = 0;
        long result = samples.applyAsLong(0);
        for (int i = 0; i < count; i++) {
            final long color = samples.applyAsLong(i);
            int matches = 1;
            for (int j = i + 1; j < count; j++) {
                if (color == samples.applyAsLong(j)) {
                    matches++;
                }
            }
            if (matches > best) {
                best = matches;
                result = color;
                if (best > count / 2) {
                    break;
                }
            }
        }
        return result;
    }

    /** Bedrock 1.26.70.3 logs expose bark to the map when their pillar axis is horizontal. */
    public static int color(final String identifier, final String pillarAxis) {
        if (!"x".equals(pillarAxis) && !"z".equals(pillarAxis)) return color(identifier);
        return switch (identifier) {
            case "oak_log", "jungle_log", "mangrove_log" -> 0x315681;
            case "acacia_log", "pale_oak_log" -> 0x707070;
            case "spruce_log" -> 0x334C66;
            case "birch_log" -> 0xF5FCFF;
            case "cherry_log" -> 0x232939;
            default -> color(identifier);
        };
    }

    public static int color(final String identifier) {
        return switch (identifier) {
            // Bedrock 1.26.70.3 showed the terrain below these blocks on the test floors.
            case "acacia_button", "activator_rail", "bamboo_button", "barrier", "birch_button",
                    "black_concrete_double_slab", "black_concrete_slab", "black_concrete_stairs",
                    "black_wool_double_slab", "black_wool_slab", "black_wool_stairs", "blue_wool_double_slab",
                    "blue_wool_slab", "blue_wool_stairs", "brown_concrete_double_slab", "brown_concrete_slab",
                    "brown_concrete_stairs", "brown_wool_double_slab", "brown_wool_slab", "brown_wool_stairs",
                    "calcite_double_slab", "calcite_pillar", "calcite_slab", "calcite_stairs", "calcite_wall",
                    "cherry_button", "chiseled_packed_ice", "chiseled_soulshale", "creeper_head", "crimson_button",
                    "cyan_concrete_double_slab",
                    "cyan_concrete_slab", "cyan_concrete_stairs", "cyan_wool_double_slab",
                    "dark_oak_button", "detector_rail",
                    "golden_rail", "ladder", "light_gray_concrete_double_slab", "light_gray_concrete_slab",
                    "light_gray_concrete_stairs", "mangrove_button", "shelf_mushroom" -> TRANSPARENT;
            case "black_candle_cake", "black_stained_glass_pane", "blue_candle_cake", "blue_concrete_double_slab",
                    "blue_concrete_slab", "blue_concrete_stairs", "blue_stained_glass_pane", "brown_candle_cake",
                    "brown_stained_glass_pane", "cake", "colored_torch_blue", "colored_torch_green",
                    "colored_torch_red", "copper_bars", "copper_chain", "copper_torch", "cyan_candle_cake",
                    "cyan_stained_glass_pane", "cyan_wool_slab", "cyan_wool_stairs", "dragon_head", "end_rod",
                    "exposed_copper_bars", "exposed_copper_chain", "flower_pot", "frame", "glass", "glass_pane",
                    "gray_candle_cake", "gray_concrete_double_slab", "gray_concrete_slab", "gray_concrete_stairs",
                    "gray_stained_glass_pane", "gray_wool_double_slab", "gray_wool_slab", "gray_wool_stairs",
                    "green_candle_cake", "green_concrete_double_slab", "green_concrete_slab", "green_concrete_stairs",
                    "green_stained_glass_pane", "green_wool_double_slab", "green_wool_slab", "green_wool_stairs",
                    "hard_black_stained_glass_pane", "hard_blue_stained_glass_pane", "hard_brown_stained_glass_pane",
                    "hard_cyan_stained_glass_pane", "hard_glass", "hard_glass_pane", "hard_gray_stained_glass_pane",
                    "hard_green_stained_glass_pane", "hard_light_blue_stained_glass_pane",
                    "hard_light_gray_stained_glass_pane", "hard_lime_stained_glass_pane",
                    "hard_magenta_stained_glass_pane", "hard_orange_stained_glass_pane",
                    "hard_pink_stained_glass_pane", "hard_purple_stained_glass_pane", "hard_red_stained_glass_pane",
                    "hard_white_stained_glass_pane", "hard_yellow_stained_glass_pane", "invisible_bedrock",
                    "iron_bars", "iron_chain", "lever", "light_blue_candle_cake", "light_blue_concrete_double_slab",
                    "light_blue_concrete_slab", "light_blue_concrete_stairs", "light_blue_stained_glass_pane",
                    "light_blue_wool_double_slab", "light_blue_wool_slab", "light_blue_wool_stairs",
                    "light_gray_candle_cake", "light_gray_stained_glass_pane", "light_gray_wool_double_slab",
                    "light_gray_wool_slab", "light_gray_wool_stairs", "lime_candle_cake", "lime_concrete_double_slab",
                    "lime_concrete_slab", "lime_concrete_stairs", "lime_stained_glass_pane", "lime_wool_double_slab",
                    "lime_wool_slab", "lime_wool_stairs", "magenta_candle_cake", "magenta_concrete_double_slab",
                    "magenta_concrete_slab", "magenta_concrete_stairs", "magenta_stained_glass_pane",
                    "magenta_wool_double_slab", "magenta_wool_slab", "magenta_wool_stairs", "orange_candle_cake",
                    "orange_concrete_double_slab", "orange_concrete_slab", "orange_concrete_stairs",
                    "orange_stained_glass_pane", "orange_wool_double_slab", "orange_wool_slab", "orange_wool_stairs",
                    "oxidized_copper_bars", "oxidized_copper_chain", "packed_ice_brick_double_slab",
                    "packed_ice_brick_slab", "packed_ice_brick_stairs", "packed_ice_brick_wall", "packed_ice_bricks",
                    "piglin_head", "pink_candle_cake", "pink_concrete_double_slab", "pink_concrete_slab",
                    "pink_concrete_stairs", "pink_petals", "pink_stained_glass_pane", "pink_wool_double_slab",
                    "pink_wool_slab", "pink_wool_stairs", "player_head", "pointed_dripstone", "polished_calcite",
                    "polished_calcite_brick_double_slab", "polished_calcite_brick_slab",
                    "polished_calcite_brick_stairs", "polished_calcite_brick_wall", "polished_calcite_bricks",
                    "polished_calcite_double_slab", "polished_calcite_slab", "polished_calcite_stairs",
                    "polished_calcite_wall", "purple_candle_cake", "purple_concrete_double_slab",
                    "purple_concrete_slab", "purple_concrete_stairs", "purple_stained_glass_pane",
                    "purple_wool_double_slab", "purple_wool_slab", "purple_wool_stairs", "red_candle_cake",
                    "red_concrete_double_slab", "red_concrete_slab", "red_concrete_stairs", "red_stained_glass_pane",
                    "red_wool_double_slab", "red_wool_slab", "red_wool_stairs", "skeleton_skull",
                    "snow_brick_double_slab", "snow_brick_slab", "snow_brick_stairs", "snow_brick_wall",
                    "snow_bricks", "sulfur_spike", "torch", "trip_wire", "waxed_copper_bars", "waxed_copper_chain",
                    "waxed_exposed_copper_bars", "waxed_exposed_copper_chain", "waxed_oxidized_copper_bars",
                    "waxed_oxidized_copper_chain", "waxed_weathered_copper_bars", "waxed_weathered_copper_chain",
                    "weathered_copper_bars", "weathered_copper_chain", "white_candle_cake",
                    "white_concrete_double_slab", "white_concrete_slab", "white_concrete_stairs",
                    "white_stained_glass_pane", "white_wool_double_slab", "white_wool_slab", "white_wool_stairs",
                    "wither_skeleton_skull", "yellow_candle_cake", "yellow_concrete_double_slab",
                    "yellow_concrete_slab", "yellow_concrete_stairs", "yellow_stained_glass_pane",
                    "yellow_wool_double_slab", "yellow_wool_slab", "yellow_wool_stairs", "zombie_head" -> TRANSPARENT;
            // Bedrock 1.26.70.3 map colors, packed in little-endian RGB order.
            case "border_block" -> 0x0000FF;
            case "chiseled_nether_bricks", "cracked_nether_bricks", "crimson_double_slab", "crimson_fence",
                    "crimson_fungus", "crimson_hanging_sign", "crimson_pressure_plate", "crimson_roots",
                    "crimson_slab", "crimson_standing_sign", "crimson_trapdoor", "crimson_wall_sign", "magma",
                    "nether_brick", "nether_brick_double_slab",
                    "nether_brick_fence", "nether_brick_slab", "nether_brick_stairs", "nether_brick_wall",
                    "nether_gold_ore", "netherrack", "quartz_ore", "red_nether_brick", "red_nether_brick_double_slab",
                    "red_nether_brick_slab", "red_nether_brick_stairs", "red_nether_brick_wall", "weeping_vines" -> 0x000270;
            case "short_dry_grass", "tall_dry_grass" -> 0x00FFFF;
            case "black_terracotta" -> 0x101625;
            case "ancient_debris", "basalt", "black_candle", "black_carpet", "black_concrete", "black_concrete_powder",
                    "black_glazed_terracotta", "black_shulker_box", "black_stained_glass", "black_wool", "blackstone",
                    "blackstone_double_slab", "blackstone_slab", "blackstone_stairs", "blackstone_wall",
                    "chiseled_polished_blackstone", "coal_block", "cracked_polished_blackstone_bricks",
                    "crying_obsidian", "gilded_blackstone", "glowingobsidian", "hard_black_stained_glass",
                    "netherite_block", "obsidian", "polished_basalt", "polished_blackstone",
                    "polished_blackstone_brick_double_slab", "polished_blackstone_brick_slab",
                    "polished_blackstone_brick_stairs", "polished_blackstone_brick_wall",
                    "polished_blackstone_bricks", "polished_blackstone_double_slab",
                    "polished_blackstone_pressure_plate", "polished_blackstone_slab", "polished_blackstone_stairs",
                    "polished_blackstone_wall", "respawn_anchor", "smooth_basalt" -> 0x191919;
            case "hard_lime_stained_glass", "lime_candle", "lime_carpet", "lime_concrete", "lime_concrete_powder",
                    "lime_glazed_terracotta",
                    "lime_shulker_box", "lime_stained_glass", "lime_wool", "melon_block" -> 0x19CC7F;
            case "crimson_hyphae", "stripped_crimson_hyphae" -> 0x1D195C;
            case "cherry_wood", "chiseled_tuff", "chiseled_tuff_bricks", "gray_terracotta", "polished_tuff",
                    "polished_tuff_double_slab", "polished_tuff_slab", "polished_tuff_stairs", "polished_tuff_wall",
                    "tuff", "tuff_brick_double_slab", "tuff_brick_slab", "tuff_brick_stairs", "tuff_brick_wall",
                    "tuff_bricks", "tuff_double_slab", "tuff_slab", "tuff_stairs", "tuff_wall" -> 0x232939;
            case "brown_terracotta", "dripstone_block" -> 0x23324C;
            case "chiseled_resin_bricks", "orange_terracotta", "resin_block", "resin_brick_double_slab",
                    "resin_brick_slab", "resin_brick_stairs", "resin_brick_wall", "resin_bricks" -> 0x24529F;
            case "yellow_terracotta" -> 0x2485BA;
            case "closed_eyeblossom", "green_terracotta" -> 0x2A524C;
            case "decorated_pot", "red_terracotta" -> 0x2E3C8E;
            case "acacia_sapling", "allium", "azalea", "azalea_leaves", "azalea_leaves_flowered", "azure_bluet",
                    "bamboo", "beetroot", "big_dripleaf", "birch_sapling", "blue_orchid", "bush", "cactus",
                    "cave_vines", "cave_vines_body_with_berries", "cave_vines_head_with_berries",
                    "carrots", "cornflower",
                    "dandelion", "dark_oak_sapling", "firefly_bush", "flowering_azalea", "golden_dandelion",
                    "hanging_roots", "jungle_sapling",
                    "large_fern", "lilac", "lily_of_the_valley", "mangrove_propagule", "melon_stem", "oak_sapling",
                    "orange_tulip", "oxeye_daisy", "peony", "pink_tulip", "pitcher_crop", "pitcher_plant", "poppy",
                    "potatoes", "pumpkin_stem", "red_tulip", "rose_bush", "small_dripleaf_block", "spore_blossom", "spruce_sapling",
                    "sunflower",
                    "sweet_berry_bush", "tall_grass", "torchflower", "white_tulip", "wildflowers", "wither_rose" -> 0x007C00;
            case "birch_leaves" -> 0x2E5A45;
            case "crimson_nylium" -> 0x3130BD;
            case "mangrove_roots", "mangrove_shelf", "muddy_mangrove_roots", "podzol", "poplar_wood",
                    "spruce_door", "spruce_double_slab", "spruce_fence", "spruce_fence_gate", "spruce_hanging_sign",
                    "spruce_log",
                    "spruce_planks", "spruce_pressure_plate", "spruce_shelf", "spruce_slab", "spruce_stairs",
                    "spruce_standing_sign", "spruce_trapdoor", "spruce_wall_sign", "spruce_wood", "stripped_spruce_log",
                    "stripped_spruce_wood" -> 0x315681;
            case "brick_block", "brick_double_slab", "brick_slab", "brick_stairs", "brick_wall", "chiseled_cinnabar",
                    "cinnabar", "cinnabar_brick_double_slab", "cinnabar_brick_slab", "cinnabar_brick_stairs",
                    "cinnabar_brick_wall", "cinnabar_bricks", "cinnabar_double_slab", "cinnabar_slab",
                    "cinnabar_stairs", "cinnabar_wall", "enchanting_table", "fire_coral_block", "hard_red_stained_glass",
                    "mangrove_door", "mangrove_double_slab", "mangrove_fence", "mangrove_fence_gate",
                    "mangrove_hanging_sign",
                    "mangrove_log", "mangrove_planks", "mangrove_pressure_plate", "mangrove_slab", "mangrove_stairs",
                    "mangrove_standing_sign", "mangrove_wall_sign", "mangrove_wood",
                    "nether_wart", "nether_wart_block",
                    "polished_cinnabar", "polished_cinnabar_double_slab", "polished_cinnabar_slab",
                    "polished_cinnabar_stairs", "polished_cinnabar_wall", "red_candle", "red_carpet", "red_concrete",
                    "red_concrete_powder",
                    "red_glazed_terracotta", "red_mushroom", "red_mushroom_block", "red_poplar_leaves",
                    "red_shulker_box", "red_stained_glass", "red_wool", "shroomlight", "sniffer_egg",
                    "stripped_mangrove_log", "stripped_mangrove_wood" -> 0x333399;
            case "brown_candle", "brown_carpet", "brown_concrete", "brown_concrete_powder", "brown_glazed_terracotta",
                    "brown_mushroom",
                    "brown_shulker_box", "brown_stained_glass", "brown_wool", "dark_oak_door", "dark_oak_double_slab",
                    "dark_oak_fence", "dark_oak_fence_gate", "dark_oak_hanging_sign", "dark_oak_log",
                    "dark_oak_planks", "dark_oak_pressure_plate", "dark_oak_shelf", "dark_oak_slab",
                    "dark_oak_stairs", "dark_oak_trapdoor", "dark_oak_wood",
                    "darkoak_standing_sign", "darkoak_wall_sign", "hard_brown_stained_glass",
                    "leaf_litter", "soul_sand", "soul_soil", "stripped_dark_oak_log",
                    "stripped_dark_oak_wood" -> 0x334C66;
            case "dried_kelp_block", "end_portal_frame", "green_candle", "green_carpet", "green_concrete",
                    "green_concrete_powder",
                    "green_glazed_terracotta", "green_shulker_box", "green_stained_glass", "green_wool",
                    "hard_green_stained_glass", "moss_block", "moss_carpet" -> 0x337F66;
            case "acacia_door", "acacia_double_slab", "acacia_fence", "acacia_fence_gate",
                    "acacia_hanging_sign", "acacia_log",
                    "acacia_planks", "acacia_pressure_plate", "acacia_shelf", "acacia_slab", "acacia_stairs",
                    "acacia_standing_sign", "acacia_trapdoor", "acacia_wall_sign", "carved_pumpkin",
                    "chiseled_copper", "chiseled_red_sandstone",
                    "copper_block", "copper_bulb", "copper_chest", "copper_door",
                    "copper_golem_statue", "copper_grate",
                    "copper_lantern", "cut_copper", "cut_copper_slab", "cut_copper_stairs", "cut_red_sandstone",
                    "cut_red_sandstone_double_slab", "cut_red_sandstone_slab", "double_cut_copper_slab",
                    "hard_orange_stained_glass", "hardened_clay", "honey_block", "honeycomb_block", "lightning_rod",
                    "lit_pumpkin", "open_eyeblossom", "orange_candle", "orange_carpet", "orange_concrete",
                    "orange_concrete_powder",
                    "orange_glazed_terracotta", "orange_poplar_leaves", "orange_shulker_box", "orange_stained_glass",
                    "orange_wool", "pumpkin", "raw_copper_block", "red_sandstone", "red_sandstone_double_slab",
                    "red_sandstone_slab", "red_sandstone_stairs", "red_sandstone_wall", "smooth_red_sandstone",
                    "smooth_red_sandstone_double_slab", "smooth_red_sandstone_slab", "smooth_red_sandstone_stairs",
                    "stripped_acacia_log", "waxed_chiseled_copper", "waxed_copper", "waxed_copper_bulb",
                    "waxed_copper_chest", "waxed_copper_door", "waxed_copper_golem_statue", "waxed_copper_grate",
                    "waxed_copper_lantern",
                    "waxed_cut_copper", "waxed_cut_copper_slab", "waxed_cut_copper_stairs",
                    "waxed_double_cut_copper_slab" -> 0x337FD8;
            case "bamboo_block", "bamboo_door", "bamboo_double_slab", "bamboo_fence", "bamboo_fence_gate",
                    "bamboo_hanging_sign",
                    "bamboo_mosaic", "bamboo_mosaic_double_slab", "bamboo_mosaic_slab", "bamboo_mosaic_stairs",
                    "bamboo_planks", "bamboo_pressure_plate", "bamboo_shelf", "bamboo_slab", "bamboo_stairs",
                    "bamboo_standing_sign", "bamboo_trapdoor", "bamboo_wall_sign", "bee_nest", "chiseled_sulfur",
                    "hard_yellow_stained_glass", "hay_block",
                    "horn_coral_block", "polished_sulfur", "polished_sulfur_double_slab", "polished_sulfur_slab",
                    "polished_sulfur_stairs", "polished_sulfur_wall", "sponge", "straw_bed", "stripped_bamboo_block",
                    "sulfur", "sulfur_brick_double_slab", "sulfur_brick_slab", "sulfur_brick_stairs",
                    "sulfur_brick_wall", "sulfur_bricks", "sulfur_double_slab", "sulfur_slab", "sulfur_stairs",
                    "sulfur_wall", "wet_sponge", "wheat", "yellow_candle", "yellow_carpet", "yellow_concrete",
                    "yellow_concrete_powder",
                    "yellow_glazed_terracotta", "yellow_poplar_leaves", "yellow_shulker_box", "yellow_stained_glass",
                    "yellow_wool" -> 0x33E5E5;
            case "spruce_leaves" -> 0x345234;
            case "lime_terracotta" -> 0x357567;
            case "slime" -> 0x38B27F;
            case "emerald_block" -> 0x3AD900;
            case "stripped_warped_hyphae", "warped_hyphae" -> 0x3E2C56;
            case "allow", "bamboo_sapling", "barrel", "beehive", "bookshelf", "camera", "cartography_table",
                    "chest", "chiseled_bookshelf",
                    "composter", "crafting_table", "daylight_detector", "daylight_detector_inverted",
                    "deadbush", "fence_gate",
                    "fletching_table", "lectern", "loom",
                    "noteblock", "oak_double_slab", "oak_fence", "oak_hanging_sign", "oak_log", "oak_planks",
                    "oak_shelf", "oak_slab", "oak_stairs", "oak_wood", "petrified_oak_double_slab",
                    "petrified_oak_slab", "smithing_table", "standing_banner", "standing_sign", "stripped_oak_log",
                    "stripped_oak_wood", "trapdoor", "trapped_chest", "wooden_door",
                    "wooden_pressure_plate" -> 0x48778F;
            case "acacia_wood", "dead_brain_coral", "dead_brain_coral_block", "dead_brain_coral_fan",
                    "dead_brain_coral_wall_fan", "dead_bubble_coral", "dead_bubble_coral_block",
                    "dead_bubble_coral_fan",
                    "dead_bubble_coral_wall_fan", "dead_fire_coral", "dead_fire_coral_block", "dead_fire_coral_fan",
                    "dead_fire_coral_wall_fan",
                    "dead_horn_coral", "dead_horn_coral_block", "dead_horn_coral_fan",
                    "dead_horn_coral_wall_fan", "dead_tube_coral", "dead_tube_coral_block",
                    "dead_tube_coral_fan", "dead_tube_coral_wall_fan",
                    "dried_ghast", "gray_candle", "gray_carpet", "gray_concrete", "gray_concrete_powder",
                    "gray_glazed_terracotta", "gray_shulker_box",
                    "gray_stained_glass", "gray_wool", "hard_gray_stained_glass", "stripped_acacia_wood",
                    "tinted_glass" -> 0x4C4C4C;
            case "brown_mushroom_block", "coarse_dirt", "dirt", "dirt_with_roots", "farmland", "granite",
                    "granite_double_slab", "granite_slab", "granite_stairs", "granite_wall", "grass_path",
                    "info_update", "info_update2", "jukebox", "jungle_door", "jungle_double_slab", "jungle_fence",
                    "jungle_fence_gate", "jungle_hanging_sign", "jungle_log", "jungle_planks",
                    "jungle_pressure_plate", "jungle_shelf", "jungle_slab", "jungle_stairs", "jungle_standing_sign",
                    "jungle_trapdoor", "jungle_wall_sign", "jungle_wood", "packed_mud", "polished_granite",
                    "polished_granite_double_slab", "polished_granite_slab", "polished_granite_stairs", "reserved6",
                    "stripped_jungle_log", "stripped_jungle_wood" -> 0x4D6D97;
            case "bell", "gold_block", "light_weighted_pressure_plate", "potent_sulfur", "raw_gold_block" -> 0x4DEEFA;
            case "cherry_hanging_sign", "pink_terracotta", "stripped_cherry_wood" -> 0x4E4DA0;
            case "purple_terracotta" -> 0x58497A;
            case "blue_terracotta" -> 0x5C3E4C;
            case "cyan_terracotta", "mud" -> 0x5C5C57;
            case "crimson_door", "crimson_fence_gate", "crimson_planks", "crimson_shelf",
                    "crimson_stairs", "crimson_stem",
                    "stripped_crimson_stem" -> 0x613F94;
            case "exposed_chiseled_copper", "exposed_copper", "exposed_copper_bulb", "exposed_copper_chest",
                    "exposed_copper_door", "exposed_copper_golem_statue", "exposed_copper_grate",
                    "exposed_copper_lantern",
                    "exposed_cut_copper", "exposed_cut_copper_slab", "exposed_cut_copper_stairs",
                    "exposed_double_cut_copper_slab", "exposed_lightning_rod", "light_gray_terracotta",
                    "mud_brick_double_slab", "mud_brick_slab", "mud_brick_stairs", "mud_brick_wall", "mud_bricks",
                    "waxed_exposed_chiseled_copper", "waxed_exposed_copper", "waxed_exposed_copper_bulb",
                    "waxed_exposed_copper_chest", "waxed_exposed_copper_door", "waxed_exposed_copper_golem_statue",
                    "waxed_exposed_copper_grate",
                    "waxed_exposed_copper_lantern", "waxed_exposed_cut_copper", "waxed_exposed_cut_copper_slab",
                    "waxed_exposed_cut_copper_stairs", "waxed_exposed_double_cut_copper_slab",
                    "waxed_exposed_lightning_rod", "waxed_lightning_rod" -> 0x626B87;
            case "chiseled_deepslate", "cobbled_deepslate", "cobbled_deepslate_double_slab", "cobbled_deepslate_slab",
                    "cobbled_deepslate_stairs", "cobbled_deepslate_wall", "cracked_deepslate_bricks",
                    "cracked_deepslate_tiles", "deepslate", "deepslate_brick_double_slab", "deepslate_brick_slab",
                    "deepslate_brick_stairs", "deepslate_brick_wall", "deepslate_bricks", "deepslate_coal_ore",
                    "deepslate_copper_ore", "deepslate_diamond_ore", "deepslate_emerald_ore", "deepslate_gold_ore",
                    "deepslate_iron_ore", "deepslate_lapis_ore", "deepslate_tile_double_slab", "deepslate_tile_slab",
                    "deepslate_tile_stairs", "deepslate_tile_wall", "deepslate_tiles", "infested_deepslate",
                    "polished_deepslate", "polished_deepslate_double_slab", "polished_deepslate_slab",
                    "polished_deepslate_stairs", "polished_deepslate_wall", "reinforced_deepslate" -> 0x646464;
            case "magenta_terracotta" -> 0x6C5795;
            case "andesite", "andesite_double_slab", "andesite_slab", "andesite_stairs", "andesite_wall", "bedrock",
                    "blast_furnace", "cauldron", "chemical_heat", "chiseled_stone_bricks", "coal_ore", "cobblestone",
                    "cobblestone_double_slab", "cobblestone_slab", "cobblestone_wall", "copper_ore",
                    "cracked_stone_bricks", "crafter", "deny", "diamond_ore", "dispenser", "dropper", "emerald_ore",
                    "ender_chest", "furnace", "gold_ore", "gravel", "hopper", "infested_chiseled_stone_bricks",
                    "infested_cobblestone", "infested_cracked_stone_bricks", "infested_mossy_stone_bricks",
                    "infested_stone", "infested_stone_bricks", "iron_ore", "lapis_ore", "lit_blast_furnace",
                    "lit_furnace", "lit_smoker", "mossy_cobblestone", "mossy_cobblestone_double_slab",
                    "mossy_cobblestone_slab", "mossy_cobblestone_stairs", "mossy_cobblestone_wall",
                    "mossy_stone_brick_double_slab", "mossy_stone_brick_slab", "mossy_stone_brick_stairs",
                    "mossy_stone_brick_wall", "mossy_stone_bricks", "normal_stone_double_slab", "normal_stone_slab",
                    "normal_stone_stairs", "pale_oak_wood", "polished_andesite", "polished_andesite_double_slab",
                    "polished_andesite_slab", "polished_andesite_stairs", "smoker", "smooth_stone",
                    "smooth_stone_double_slab", "smooth_stone_slab", "stone", "stone_brick_double_slab",
                    "stone_brick_slab", "stone_brick_stairs", "stone_brick_wall", "stone_bricks",
                    "stone_pressure_plate", "stone_stairs", "stonecutter", "stonecutter_block" -> 0x707070;
            case "element_104", "element_105", "element_106", "element_107", "element_108", "element_109",
                    "element_110", "element_111", "element_112", "element_21", "element_22", "element_23",
                    "element_24", "element_25", "element_26", "element_27", "element_28", "element_29", "element_30",
                    "element_39", "element_40", "element_41", "element_42", "element_43", "element_44", "element_45",
                    "element_46", "element_47", "element_48", "element_72", "element_73", "element_74", "element_75",
                    "element_76", "element_77", "element_78", "element_79", "element_80" -> 0x828282;
            case "warped_wart_block" -> 0x85B414;
            case "oxidized_chiseled_copper", "oxidized_copper", "oxidized_copper_bulb", "oxidized_copper_chest",
                    "oxidized_copper_door", "oxidized_copper_golem_statue", "oxidized_copper_grate",
                    "oxidized_copper_lantern",
                    "oxidized_cut_copper", "oxidized_cut_copper_slab", "oxidized_cut_copper_stairs",
                    "oxidized_double_cut_copper_slab", "oxidized_lightning_rod", "warped_nylium",
                    "waxed_oxidized_chiseled_copper", "waxed_oxidized_copper", "waxed_oxidized_copper_bulb",
                    "waxed_oxidized_copper_chest", "waxed_oxidized_copper_door", "waxed_oxidized_copper_golem_statue",
                    "waxed_oxidized_copper_grate", "waxed_oxidized_copper_lantern", "waxed_oxidized_cut_copper",
                    "waxed_oxidized_cut_copper_slab", "waxed_oxidized_cut_copper_stairs",
                    "waxed_oxidized_double_cut_copper_slab", "waxed_oxidized_lightning_rod" -> 0x867E16;
            case "light_blue_terracotta" -> 0x8A6C70;
            case "stripped_warped_stem", "warped_door", "warped_fence_gate", "warped_planks", "warped_shelf",
                    "warped_stairs",
                    "warped_stem", "waxed_weathered_chiseled_copper", "waxed_weathered_copper",
                    "waxed_weathered_copper_bulb", "waxed_weathered_copper_chest",
                    "waxed_weathered_copper_door", "waxed_weathered_copper_golem_statue",
                    "waxed_weathered_copper_grate",
                    "waxed_weathered_copper_lantern", "waxed_weathered_cut_copper", "waxed_weathered_cut_copper_slab",
                    "waxed_weathered_cut_copper_stairs", "waxed_weathered_double_cut_copper_slab",
                    "waxed_weathered_lightning_rod", "weathered_chiseled_copper", "weathered_copper",
                    "weathered_copper_bulb", "weathered_copper_chest", "weathered_copper_door",
                    "weathered_copper_golem_statue",
                    "weathered_copper_grate", "weathered_copper_lantern", "weathered_cut_copper",
                    "weathered_cut_copper_slab", "weathered_cut_copper_stairs", "weathered_double_cut_copper_slab",
                    "weathered_lightning_rod" -> 0x8C8E3A;
            case "raw_iron_block" -> 0x93AFD8;
            case "glow_lichen", "verdant_froglight" -> 0x96A77F;
            case "cyan_candle", "cyan_carpet", "cyan_concrete", "cyan_concrete_powder", "cyan_glazed_terracotta",
                    "cyan_shulker_box",
                    "cyan_stained_glass", "cyan_wool", "hard_cyan_stained_glass", "nether_sprouts", "prismarine",
                    "prismarine_double_slab", "prismarine_slab", "prismarine_stairs", "prismarine_wall",
                    "warped_double_slab", "warped_fence", "warped_fungus", "warped_hanging_sign",
                    "warped_pressure_plate", "warped_roots", "warped_slab", "warped_standing_sign", "warped_trapdoor",
                    "twisting_vines", "warped_wall_sign" -> 0x997F4C;
            case "hard_light_gray_stained_glass", "jigsaw", "light_gray_candle", "light_gray_carpet",
                    "light_gray_concrete", "light_gray_concrete_powder", "light_gray_shulker_box",
                    "light_gray_stained_glass", "light_gray_wool",
                    "pale_hanging_moss", "pale_moss_block", "pale_moss_carpet", "poplar_door", "poplar_double_slab", "poplar_fence",
                    "poplar_fence_gate",
                    "poplar_hanging_sign", "poplar_log", "poplar_planks", "poplar_pressure_plate", "poplar_shelf",
                    "poplar_slab", "poplar_stairs", "poplar_standing_sign", "poplar_trapdoor",
                    "poplar_wall_sign", "silver_glazed_terracotta", "stripped_poplar_log",
                    "stripped_poplar_wood" -> 0x999999;
            case "calcite", "cherry_door", "cherry_double_slab", "cherry_fence", "cherry_fence_gate",
                    "cherry_log", "cherry_planks",
                    "cherry_pressure_plate", "cherry_shelf", "cherry_slab", "cherry_stairs", "cherry_standing_sign",
                    "cherry_trapdoor", "cherry_wall_sign", "stripped_cherry_log", "white_terracotta" -> 0xA1B1D1;
            case "birch_door", "birch_double_slab", "birch_fence", "birch_fence_gate",
                    "birch_hanging_sign", "birch_log",
                    "birch_planks", "birch_pressure_plate", "birch_shelf", "birch_slab", "birch_stairs",
                    "birch_standing_sign", "birch_trapdoor", "birch_wall_sign", "birch_wood", "bone_block",
                    "candle", "chiseled_sandstone",
                    "cut_sandstone", "cut_sandstone_double_slab", "cut_sandstone_slab", "end_brick_stairs",
                    "end_bricks", "end_stone", "end_stone_brick_double_slab", "end_stone_brick_slab",
                    "end_stone_brick_wall", "glowstone", "ochre_froglight", "sand", "sandstone", "sandstone_double_slab",
                    "sandstone_slab", "sandstone_stairs", "sandstone_wall", "smooth_sandstone",
                    "smooth_sandstone_double_slab", "smooth_sandstone_slab", "smooth_sandstone_stairs",
                    "stripped_birch_log", "stripped_birch_wood", "turtle_egg" -> 0xA3E9F7;
            case "brain_coral_block", "cactus_flower", "cherry_leaves", "cherry_sapling",
                    "hard_pink_stained_glass", "pearlescent_froglight", "pink_candle",
                    "pink_carpet", "pink_concrete", "pink_concrete_powder", "pink_glazed_terracotta",
                    "pink_shulker_box",
                    "pink_stained_glass", "pink_wool" -> 0xA57FF2;
            case "anvil", "brewing_stand", "chipped_anvil", "copper_trapdoor", "damaged_anvil",
                    "exposed_copper_trapdoor", "grindstone", "heavy_core", "heavy_weighted_pressure_plate",
                    "iron_block", "iron_door", "iron_trapdoor", "lantern", "netherreactor", "oxidized_copper_trapdoor",
                    "pale_oak_leaves", "pale_oak_sapling", "poplar_sapling", "soul_lantern", "waxed_copper_trapdoor",
                    "waxed_exposed_copper_trapdoor", "waxed_oxidized_copper_trapdoor",
                    "waxed_weathered_copper_trapdoor", "weathered_copper_trapdoor" -> 0xA7A7A7;
            case "blue_candle", "blue_carpet", "blue_concrete", "blue_concrete_powder", "blue_glazed_terracotta",
                    "blue_shulker_box",
                    "blue_stained_glass", "blue_wool", "hard_blue_stained_glass", "tube_coral_block" -> 0xB24C33;
            case "clay" -> 0xB8A8A4;
            case "mushroom_stem", "web", "white_candle" -> 0xC7C7C7;
            case "amethyst_block", "amethyst_cluster", "bubble_coral_block", "budding_amethyst",
                    "chorus_flower", "chorus_plant",
                    "hard_purple_stained_glass", "large_amethyst_bud", "medium_amethyst_bud", "mycelium",
                    "purple_candle", "purple_carpet", "purple_concrete", "purple_concrete_powder",
                    "purple_glazed_terracotta",
                    "purple_shulker_box", "purple_stained_glass", "purple_wool", "small_amethyst_bud",
                    "undyed_shulker_box" -> 0xCD5A99;
            case "beacon", "conduit", "dark_prismarine", "dark_prismarine_double_slab", "dark_prismarine_slab",
                    "dark_prismarine_stairs", "diamond_block", "prismarine_brick_double_slab",
                    "prismarine_brick_slab", "prismarine_bricks", "prismarine_bricks_stairs" -> 0xD5DB5C;
            case "deprecated_purpur_block_1", "deprecated_purpur_block_2", "hard_magenta_stained_glass",
                    "magenta_candle", "magenta_carpet", "magenta_concrete", "magenta_concrete_powder",
                    "magenta_glazed_terracotta",
                    "magenta_shulker_box", "magenta_stained_glass", "magenta_wool", "purpur_block",
                    "purpur_double_slab", "purpur_pillar", "purpur_slab", "purpur_stairs" -> 0xD84CB2;
            case "hard_light_blue_stained_glass", "icicle", "light_blue_candle", "light_blue_carpet",
                    "light_blue_concrete",
                    "light_blue_concrete_powder",
                    "light_blue_glazed_terracotta", "light_blue_shulker_box", "light_blue_stained_glass",
                    "light_blue_wool" -> 0xD89966;
            case "chiseled_quartz_block", "diorite", "diorite_double_slab", "diorite_slab", "diorite_stairs",
                    "diorite_wall", "pale_oak_door", "pale_oak_double_slab", "pale_oak_fence", "pale_oak_fence_gate",
                    "pale_oak_hanging_sign", "pale_oak_log", "pale_oak_planks", "pale_oak_pressure_plate",
                    "pale_oak_shelf", "pale_oak_slab", "pale_oak_stairs", "pale_oak_standing_sign",
                    "pale_oak_trapdoor", "pale_oak_wall_sign", "polished_diorite", "polished_diorite_double_slab",
                    "polished_diorite_slab",
                    "polished_diorite_stairs", "quartz_block", "quartz_bricks", "quartz_double_slab", "quartz_pillar",
                    "quartz_slab", "quartz_stairs", "sea_lantern", "smooth_quartz", "smooth_quartz_double_slab",
                    "smooth_quartz_slab", "smooth_quartz_stairs", "stripped_pale_oak_log", "stripped_pale_oak_wood" -> 0xF5FCFF;
            case "seagrass" -> 0xFF4040;
            case "lapis_block" -> 0xFF804A;
            case "blue_ice", "brittle_ice", "frosted_ice", "ice", "ice_crystal", "packed_ice" -> 0xFFA0A0;
            case "compound_creator", "element_constructor", "hard_white_stained_glass", "lab_table", "lodestone",
                    "material_reducer", "snow", "snow_layer", "target", "white_carpet",
                    "white_concrete", "white_concrete_powder", "white_glazed_terracotta",
                    "white_shulker_box", "white_stained_glass", "white_wool" -> 0xFFFFFF;
            case "element_12", "element_20", "element_38", "element_4", "element_56", "element_88" -> 0xC1A533;
            case "element_11", "element_19", "element_3", "element_37", "element_55", "element_87" -> 0xE57C56;
            case "element_1", "element_15", "element_16", "element_34", "element_6", "element_7", "element_8" -> 0x44B27A;
            case "element_100", "element_101", "element_102", "element_103", "element_89", "element_90", "element_91",
                    "element_92", "element_93", "element_94", "element_95", "element_96", "element_97",
                    "element_98", "element_99" -> 0xCC4C7F;
            case "element_113", "element_114", "element_115", "element_116", "element_13", "element_31", "element_49",
                    "element_50", "element_81", "element_82", "element_83" -> 0x8CAAB2;
            case "element_14", "element_32", "element_33", "element_5", "element_51", "element_52", "element_84" -> 0x8487BA;
            case "element_10", "element_118", "element_18", "element_2", "element_36", "element_54", "element_86" -> 0xFC7CCE;
            case "element_57", "element_58", "element_59", "element_60", "element_61", "element_62", "element_63",
                    "element_64", "element_65", "element_66", "element_67", "element_68", "element_69", "element_70",
                    "element_71" -> 0xE29EEF;
            case "element_117", "element_17", "element_35", "element_53", "element_85", "element_9" -> 0x54C6F9;
            default -> UNKNOWN;
        };
    }
}
