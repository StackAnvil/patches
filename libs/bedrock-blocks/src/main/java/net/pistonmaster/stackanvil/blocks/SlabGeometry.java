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
package net.pistonmaster.stackanvil.blocks;

import java.util.List;
import java.util.Map;

/** Primary bounds for native hardcoded slabs and derived classes, independent of Java block shapes. */
public final class SlabGeometry {

    private static final NativeBlockGeometry LOWER = geometry(0, 0.5F);
    private static final NativeBlockGeometry UPPER = geometry(0.5F, 1);
    private static final NativeBlockGeometry DOUBLE = geometry(0, 1);

    private SlabGeometry() {
    }

    /** Null retains the existing provider for unregistered classes or unresolved property values. */
    public static NativeBlockGeometry forState(final String identifier, final Map<String, String> properties) {
        // Exact Windows 1.26.60.5 registrations, including inherited copper slab providers.
        return switch (identifier) {
            case "minecraft:acacia_slab", "minecraft:andesite_slab", "minecraft:bamboo_mosaic_slab", "minecraft:bamboo_slab",
                    "minecraft:birch_slab", "minecraft:blackstone_slab", "minecraft:brick_slab", "minecraft:cherry_slab",
                    "minecraft:cinnabar_brick_slab", "minecraft:cinnabar_slab", "minecraft:cobbled_deepslate_slab",
                    "minecraft:cobblestone_slab", "minecraft:crimson_slab", "minecraft:cut_copper_slab", "minecraft:cut_red_sandstone_slab",
                    "minecraft:cut_sandstone_slab", "minecraft:dark_oak_slab", "minecraft:dark_prismarine_slab",
                    "minecraft:deepslate_brick_slab", "minecraft:deepslate_tile_slab", "minecraft:diorite_slab",
                    "minecraft:end_stone_brick_slab", "minecraft:exposed_cut_copper_slab", "minecraft:granite_slab", "minecraft:jungle_slab",
                    "minecraft:mangrove_slab", "minecraft:mossy_cobblestone_slab", "minecraft:mossy_stone_brick_slab",
                    "minecraft:mud_brick_slab", "minecraft:nether_brick_slab", "minecraft:normal_stone_slab", "minecraft:oak_slab",
                    "minecraft:oxidized_cut_copper_slab", "minecraft:pale_oak_slab", "minecraft:petrified_oak_slab",
                    "minecraft:polished_andesite_slab", "minecraft:polished_blackstone_brick_slab", "minecraft:polished_blackstone_slab",
                    "minecraft:polished_cinnabar_slab", "minecraft:polished_deepslate_slab", "minecraft:polished_diorite_slab",
                    "minecraft:polished_granite_slab", "minecraft:polished_sulfur_slab", "minecraft:polished_tuff_slab",
                    "minecraft:poplar_slab", "minecraft:prismarine_brick_slab", "minecraft:prismarine_slab", "minecraft:purpur_slab",
                    "minecraft:quartz_slab", "minecraft:red_nether_brick_slab", "minecraft:red_sandstone_slab", "minecraft:resin_brick_slab",
                    "minecraft:sandstone_slab", "minecraft:smooth_quartz_slab", "minecraft:smooth_red_sandstone_slab",
                    "minecraft:smooth_sandstone_slab", "minecraft:smooth_stone_slab", "minecraft:spruce_slab", "minecraft:stone_brick_slab",
                    "minecraft:sulfur_brick_slab", "minecraft:sulfur_slab", "minecraft:tuff_brick_slab", "minecraft:tuff_slab",
                    "minecraft:warped_slab", "minecraft:waxed_cut_copper_slab", "minecraft:waxed_exposed_cut_copper_slab",
                    "minecraft:waxed_oxidized_cut_copper_slab", "minecraft:waxed_weathered_cut_copper_slab",
                    "minecraft:weathered_cut_copper_slab" -> switch (properties.getOrDefault("minecraft:vertical_half", "")) {
                    case "bottom" -> LOWER;
                    case "top" -> UPPER;
                    default -> null;
                };
            case "minecraft:acacia_double_slab", "minecraft:andesite_double_slab", "minecraft:bamboo_double_slab",
                    "minecraft:bamboo_mosaic_double_slab", "minecraft:birch_double_slab", "minecraft:blackstone_double_slab",
                    "minecraft:brick_double_slab", "minecraft:cherry_double_slab", "minecraft:cinnabar_brick_double_slab",
                    "minecraft:cinnabar_double_slab", "minecraft:cobbled_deepslate_double_slab", "minecraft:cobblestone_double_slab",
                    "minecraft:crimson_double_slab", "minecraft:cut_red_sandstone_double_slab", "minecraft:cut_sandstone_double_slab",
                    "minecraft:dark_oak_double_slab", "minecraft:dark_prismarine_double_slab", "minecraft:deepslate_brick_double_slab",
                    "minecraft:deepslate_tile_double_slab", "minecraft:diorite_double_slab", "minecraft:double_cut_copper_slab",
                    "minecraft:end_stone_brick_double_slab", "minecraft:exposed_double_cut_copper_slab", "minecraft:granite_double_slab",
                    "minecraft:jungle_double_slab", "minecraft:mangrove_double_slab", "minecraft:mossy_cobblestone_double_slab",
                    "minecraft:mossy_stone_brick_double_slab", "minecraft:mud_brick_double_slab", "minecraft:nether_brick_double_slab",
                    "minecraft:normal_stone_double_slab", "minecraft:oak_double_slab", "minecraft:oxidized_double_cut_copper_slab",
                    "minecraft:pale_oak_double_slab", "minecraft:petrified_oak_double_slab", "minecraft:polished_andesite_double_slab",
                    "minecraft:polished_blackstone_brick_double_slab", "minecraft:polished_blackstone_double_slab",
                    "minecraft:polished_cinnabar_double_slab", "minecraft:polished_deepslate_double_slab",
                    "minecraft:polished_diorite_double_slab", "minecraft:polished_granite_double_slab", "minecraft:polished_sulfur_double_slab",
                    "minecraft:polished_tuff_double_slab", "minecraft:poplar_double_slab", "minecraft:prismarine_brick_double_slab",
                    "minecraft:prismarine_double_slab", "minecraft:purpur_double_slab", "minecraft:quartz_double_slab",
                    "minecraft:red_nether_brick_double_slab", "minecraft:red_sandstone_double_slab", "minecraft:resin_brick_double_slab",
                    "minecraft:sandstone_double_slab", "minecraft:smooth_quartz_double_slab", "minecraft:smooth_red_sandstone_double_slab",
                    "minecraft:smooth_sandstone_double_slab", "minecraft:smooth_stone_double_slab", "minecraft:spruce_double_slab",
                    "minecraft:stone_brick_double_slab", "minecraft:sulfur_brick_double_slab", "minecraft:sulfur_double_slab",
                    "minecraft:tuff_brick_double_slab", "minecraft:tuff_double_slab", "minecraft:warped_double_slab",
                    "minecraft:waxed_double_cut_copper_slab", "minecraft:waxed_exposed_double_cut_copper_slab",
                    "minecraft:waxed_oxidized_double_cut_copper_slab", "minecraft:waxed_weathered_double_cut_copper_slab",
                    "minecraft:weathered_double_cut_copper_slab" -> DOUBLE;
            default -> null;
        };
    }

    private static NativeBlockGeometry geometry(final float minY, final float maxY) {
        return new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(0, minY, 0, 1, maxY, 1)), CustomBlockOffset.NONE);
    }

}
