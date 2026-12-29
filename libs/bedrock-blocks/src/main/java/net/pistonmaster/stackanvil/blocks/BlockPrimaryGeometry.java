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

/** Primary bounds from the pinned native class providers, independent of Java block shapes. */
public final class BlockPrimaryGeometry {

    private static final NativeBlockGeometry FULL = geometry(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    private static final NativeBlockGeometry CAMPFIRE = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.4375F, 1.0F);
    private static final NativeBlockGeometry GOLEM_STATUE = geometry(0.1875F, 0.0F, 0.1875F, 0.8125F, 0.875F, 0.8125F);
    private static final NativeBlockGeometry TURTLE_EGG = geometry(0.19999998807907104F, 0.0F, 0.19999998807907104F, 0.800000011920929F, 0.45000001788139343F, 0.800000011920929F);
    private static final NativeBlockGeometry QUARTER = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.25F, 1.0F);
    private static final NativeBlockGeometry BED = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.5625F, 1.0F);
    private static final NativeBlockGeometry HEAVY_CORE = geometry(0.25F, 0.0F, 0.25F, 0.75F, 0.5F, 0.75F);
    private static final NativeBlockGeometry CHEST = geometry(0.02500000037252903F, 0.0F, 0.02500000037252903F, 0.9750000238418579F, 0.9500000476837158F, 0.9750000238418579F);
    private static final NativeBlockGeometry SNIFFER_EGG = geometry(0.0625F, 0.0F, 0.125F, 0.9375F, 1.0F, 0.875F);
    private static final NativeBlockGeometry LECTERN = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.8999999761581421F, 1.0F);
    private static final NativeBlockGeometry ENCHANTING_TABLE = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.75F, 1.0F);
    private static final NativeBlockGeometry DECORATED_POT = geometry(0.0625F, 0.0F, 0.0625F, 0.9375F, 1.0F, 0.9375F);
    private static final NativeBlockGeometry REDSTONE_DEVICE = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
    private static final NativeBlockGeometry END_PORTAL_FRAME = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.8125F, 1.0F);
    private static final NativeBlockGeometry SCULK = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
    private static final NativeBlockGeometry DAYLIGHT_DETECTOR = geometry(0.0F, 0.0F, 0.0F, 1.0F, 0.375F, 1.0F);
    private static final NativeBlockGeometry DRIED_GHAST = geometry(0.1875F, 0.0F, 0.1875F, 0.8125F, 0.625F, 0.8125F);
    private static final NativeBlockGeometry FLOWER_POT = geometry(0.3125F, 0.0F, 0.3125F, 0.6875F, 0.375F, 0.6875F);

    private BlockPrimaryGeometry() {
    }

    /** Null preserves unresolved native providers. Call only for a registered native state. */
    public static NativeBlockGeometry forState(final String identifier, final Map<String, String> properties) {
        // Windows 1.26.60.5: exact-zero primary methods override collision and offset components.
        // Constant providers use their finalized collision component before the Legacy fallback.
        return switch (identifier) {
            case "minecraft:acacia_pressure_plate", "minecraft:acacia_sapling", "minecraft:acacia_standing_sign", "minecraft:acacia_wall_sign",
                    "minecraft:activator_rail", "minecraft:air", "minecraft:allium", "minecraft:azure_bluet", "minecraft:bamboo_pressure_plate",
                    "minecraft:bamboo_sapling", "minecraft:bamboo_standing_sign", "minecraft:bamboo_wall_sign", "minecraft:beetroot",
                    "minecraft:birch_pressure_plate", "minecraft:birch_sapling", "minecraft:birch_standing_sign", "minecraft:birch_wall_sign",
                    "minecraft:blue_orchid", "minecraft:brain_coral", "minecraft:brain_coral_fan", "minecraft:brain_coral_wall_fan",
                    "minecraft:brown_mushroom", "minecraft:bubble_column", "minecraft:bubble_coral", "minecraft:bubble_coral_fan",
                    "minecraft:bubble_coral_wall_fan", "minecraft:bush", "minecraft:cactus_flower", "minecraft:carrots", "minecraft:cave_vines",
                    "minecraft:cave_vines_body_with_berries", "minecraft:cave_vines_head_with_berries", "minecraft:chalkboard",
                    "minecraft:cherry_pressure_plate", "minecraft:cherry_sapling", "minecraft:cherry_standing_sign",
                    "minecraft:cherry_wall_sign", "minecraft:closed_eyeblossom", "minecraft:colored_torch_blue",
                    "minecraft:colored_torch_green", "minecraft:colored_torch_purple", "minecraft:colored_torch_red", "minecraft:copper_torch",
                    "minecraft:cornflower", "minecraft:crimson_fungus", "minecraft:crimson_pressure_plate", "minecraft:crimson_roots",
                    "minecraft:crimson_standing_sign", "minecraft:crimson_wall_sign", "minecraft:dandelion",
                    "minecraft:dark_oak_pressure_plate", "minecraft:dark_oak_sapling", "minecraft:darkoak_standing_sign",
                    "minecraft:darkoak_wall_sign", "minecraft:dead_brain_coral", "minecraft:dead_brain_coral_fan",
                    "minecraft:dead_brain_coral_wall_fan", "minecraft:dead_bubble_coral", "minecraft:dead_bubble_coral_fan",
                    "minecraft:dead_bubble_coral_wall_fan", "minecraft:dead_fire_coral", "minecraft:dead_fire_coral_fan",
                    "minecraft:dead_fire_coral_wall_fan", "minecraft:dead_horn_coral", "minecraft:dead_horn_coral_fan",
                    "minecraft:dead_horn_coral_wall_fan", "minecraft:dead_tube_coral", "minecraft:dead_tube_coral_fan",
                    "minecraft:dead_tube_coral_wall_fan", "minecraft:deadbush", "minecraft:detector_rail", "minecraft:fern", "minecraft:fire",
                    "minecraft:fire_coral", "minecraft:fire_coral_fan", "minecraft:fire_coral_wall_fan", "minecraft:firefly_bush",
                    "minecraft:flowing_lava", "minecraft:flowing_water", "minecraft:frame", "minecraft:frog_spawn", "minecraft:glow_frame",
                    "minecraft:glow_lichen", "minecraft:golden_dandelion", "minecraft:golden_rail", "minecraft:hanging_roots",
                    "minecraft:heavy_weighted_pressure_plate", "minecraft:horn_coral", "minecraft:horn_coral_fan",
                    "minecraft:horn_coral_wall_fan", "minecraft:jungle_pressure_plate", "minecraft:jungle_sapling",
                    "minecraft:jungle_standing_sign", "minecraft:jungle_wall_sign", "minecraft:kelp", "minecraft:large_fern", "minecraft:lava",
                    "minecraft:leaf_litter", "minecraft:lever", "minecraft:light_block_0", "minecraft:light_block_1",
                    "minecraft:light_block_10", "minecraft:light_block_11", "minecraft:light_block_12", "minecraft:light_block_13",
                    "minecraft:light_block_14", "minecraft:light_block_15", "minecraft:light_block_2", "minecraft:light_block_3",
                    "minecraft:light_block_4", "minecraft:light_block_5", "minecraft:light_block_6", "minecraft:light_block_7",
                    "minecraft:light_block_8", "minecraft:light_block_9", "minecraft:light_weighted_pressure_plate", "minecraft:lilac",
                    "minecraft:lily_of_the_valley", "minecraft:mangrove_pressure_plate", "minecraft:mangrove_propagule",
                    "minecraft:mangrove_standing_sign", "minecraft:mangrove_wall_sign", "minecraft:melon_stem", "minecraft:nether_sprouts",
                    "minecraft:nether_wart", "minecraft:oak_sapling", "minecraft:open_eyeblossom", "minecraft:orange_tulip",
                    "minecraft:oxeye_daisy", "minecraft:pale_hanging_moss", "minecraft:pale_oak_pressure_plate", "minecraft:pale_oak_sapling",
                    "minecraft:pale_oak_standing_sign", "minecraft:pale_oak_wall_sign", "minecraft:peony", "minecraft:pink_petals",
                    "minecraft:pink_tulip", "minecraft:pitcher_plant", "minecraft:polished_blackstone_pressure_plate",
                    "minecraft:poplar_pressure_plate", "minecraft:poplar_sapling", "minecraft:poplar_standing_sign",
                    "minecraft:poplar_wall_sign", "minecraft:poppy", "minecraft:portal", "minecraft:potatoes", "minecraft:pumpkin_stem",
                    "minecraft:rail", "minecraft:red_mushroom", "minecraft:red_tulip", "minecraft:redstone_torch", "minecraft:redstone_wire",
                    "minecraft:reeds", "minecraft:resin_clump", "minecraft:rose_bush", "minecraft:sculk_vein", "minecraft:sea_pickle",
                    "minecraft:seagrass", "minecraft:short_dry_grass", "minecraft:short_grass", "minecraft:small_dripleaf_block",
                    "minecraft:soul_fire", "minecraft:soul_torch", "minecraft:spore_blossom", "minecraft:spruce_pressure_plate",
                    "minecraft:spruce_sapling", "minecraft:spruce_standing_sign", "minecraft:spruce_wall_sign", "minecraft:standing_banner",
                    "minecraft:standing_sign", "minecraft:stone_pressure_plate", "minecraft:structure_void", "minecraft:sunflower",
                    "minecraft:sweet_berry_bush", "minecraft:tall_dry_grass", "minecraft:tall_grass", "minecraft:torch",
                    "minecraft:torchflower", "minecraft:torchflower_crop", "minecraft:trip_wire", "minecraft:tripwire_hook",
                    "minecraft:tube_coral", "minecraft:tube_coral_fan", "minecraft:tube_coral_wall_fan", "minecraft:twisting_vines",
                    "minecraft:underwater_torch", "minecraft:unlit_redstone_torch", "minecraft:vine", "minecraft:wall_banner",
                    "minecraft:wall_sign", "minecraft:warped_fungus", "minecraft:warped_pressure_plate", "minecraft:warped_roots",
                    "minecraft:warped_standing_sign", "minecraft:warped_wall_sign", "minecraft:water", "minecraft:web",
                    "minecraft:weeping_vines", "minecraft:wheat", "minecraft:white_tulip", "minecraft:wildflowers", "minecraft:wither_rose",
                    "minecraft:wooden_pressure_plate" -> NativeBlockGeometry.EMPTY;
            case "minecraft:acacia_leaves", "minecraft:acacia_log", "minecraft:acacia_planks", "minecraft:acacia_stairs",
                    "minecraft:acacia_wood", "minecraft:allow", "minecraft:amethyst_block", "minecraft:ancient_debris", "minecraft:andesite",
                    "minecraft:andesite_stairs", "minecraft:azalea_leaves", "minecraft:azalea_leaves_flowered", "minecraft:bamboo_block",
                    "minecraft:bamboo_mosaic", "minecraft:bamboo_mosaic_stairs", "minecraft:bamboo_planks", "minecraft:bamboo_stairs",
                    "minecraft:barrel", "minecraft:barrier", "minecraft:basalt", "minecraft:beacon", "minecraft:bedrock", "minecraft:bee_nest",
                    "minecraft:beehive", "minecraft:birch_leaves", "minecraft:birch_log", "minecraft:birch_planks", "minecraft:birch_stairs",
                    "minecraft:birch_wood", "minecraft:black_concrete", "minecraft:black_concrete_powder", "minecraft:black_glazed_terracotta",
                    "minecraft:black_stained_glass", "minecraft:black_terracotta", "minecraft:black_wool", "minecraft:blackstone",
                    "minecraft:blackstone_stairs", "minecraft:blast_furnace", "minecraft:blue_concrete", "minecraft:blue_concrete_powder",
                    "minecraft:blue_glazed_terracotta", "minecraft:blue_ice", "minecraft:blue_stained_glass", "minecraft:blue_terracotta",
                    "minecraft:blue_wool", "minecraft:bone_block", "minecraft:bookshelf", "minecraft:brain_coral_block",
                    "minecraft:brick_block", "minecraft:brick_stairs", "minecraft:brown_concrete", "minecraft:brown_concrete_powder",
                    "minecraft:brown_glazed_terracotta", "minecraft:brown_mushroom_block", "minecraft:brown_stained_glass",
                    "minecraft:brown_terracotta", "minecraft:brown_wool", "minecraft:bubble_coral_block", "minecraft:budding_amethyst",
                    "minecraft:calcite", "minecraft:camera", "minecraft:cartography_table", "minecraft:carved_pumpkin", "minecraft:cauldron",
                    "minecraft:chain_command_block", "minecraft:chemical_heat", "minecraft:cherry_leaves", "minecraft:cherry_log",
                    "minecraft:cherry_planks", "minecraft:cherry_stairs", "minecraft:cherry_wood", "minecraft:chiseled_bookshelf",
                    "minecraft:chiseled_cinnabar", "minecraft:chiseled_copper", "minecraft:chiseled_deepslate",
                    "minecraft:chiseled_nether_bricks", "minecraft:chiseled_polished_blackstone", "minecraft:chiseled_quartz_block",
                    "minecraft:chiseled_red_sandstone", "minecraft:chiseled_resin_bricks", "minecraft:chiseled_sandstone",
                    "minecraft:chiseled_stone_bricks", "minecraft:chiseled_sulfur", "minecraft:chiseled_tuff", "minecraft:chiseled_tuff_bricks",
                    "minecraft:chorus_flower", "minecraft:cinnabar", "minecraft:cinnabar_brick_stairs", "minecraft:cinnabar_bricks",
                    "minecraft:cinnabar_stairs", "minecraft:clay", "minecraft:client_request_placeholder_block", "minecraft:coal_block",
                    "minecraft:coal_ore", "minecraft:coarse_dirt", "minecraft:cobbled_deepslate", "minecraft:cobbled_deepslate_stairs",
                    "minecraft:cobblestone", "minecraft:command_block", "minecraft:composter", "minecraft:compound_creator",
                    "minecraft:copper_block", "minecraft:copper_bulb", "minecraft:copper_grate", "minecraft:copper_ore",
                    "minecraft:cracked_deepslate_bricks", "minecraft:cracked_deepslate_tiles", "minecraft:cracked_nether_bricks",
                    "minecraft:cracked_polished_blackstone_bricks", "minecraft:cracked_stone_bricks", "minecraft:crafter",
                    "minecraft:crafting_table", "minecraft:creaking_heart", "minecraft:crimson_hyphae", "minecraft:crimson_nylium",
                    "minecraft:crimson_planks", "minecraft:crimson_stairs", "minecraft:crimson_stem", "minecraft:crying_obsidian",
                    "minecraft:cut_copper", "minecraft:cut_copper_stairs", "minecraft:cut_red_sandstone", "minecraft:cut_sandstone",
                    "minecraft:cyan_concrete", "minecraft:cyan_concrete_powder", "minecraft:cyan_glazed_terracotta",
                    "minecraft:cyan_stained_glass", "minecraft:cyan_terracotta", "minecraft:cyan_wool", "minecraft:dark_oak_leaves",
                    "minecraft:dark_oak_log", "minecraft:dark_oak_planks", "minecraft:dark_oak_stairs", "minecraft:dark_oak_wood",
                    "minecraft:dark_prismarine", "minecraft:dark_prismarine_stairs", "minecraft:dead_brain_coral_block",
                    "minecraft:dead_bubble_coral_block", "minecraft:dead_fire_coral_block", "minecraft:dead_horn_coral_block",
                    "minecraft:dead_tube_coral_block", "minecraft:deepslate", "minecraft:deepslate_brick_stairs", "minecraft:deepslate_bricks",
                    "minecraft:deepslate_coal_ore", "minecraft:deepslate_copper_ore", "minecraft:deepslate_diamond_ore",
                    "minecraft:deepslate_emerald_ore", "minecraft:deepslate_gold_ore", "minecraft:deepslate_iron_ore",
                    "minecraft:deepslate_lapis_ore", "minecraft:deepslate_redstone_ore", "minecraft:deepslate_tile_stairs",
                    "minecraft:deepslate_tiles", "minecraft:deny", "minecraft:deprecated_purpur_block_1", "minecraft:deprecated_purpur_block_2",
                    "minecraft:diamond_block", "minecraft:diamond_ore", "minecraft:diorite", "minecraft:diorite_stairs", "minecraft:dirt",
                    "minecraft:dirt_with_roots", "minecraft:disc_press", "minecraft:dispenser", "minecraft:dragon_egg",
                    "minecraft:dried_kelp_block", "minecraft:dripstone_block", "minecraft:dropper", "minecraft:element_0",
                    "minecraft:element_1", "minecraft:element_10", "minecraft:element_100", "minecraft:element_101", "minecraft:element_102",
                    "minecraft:element_103", "minecraft:element_104", "minecraft:element_105", "minecraft:element_106", "minecraft:element_107",
                    "minecraft:element_108", "minecraft:element_109", "minecraft:element_11", "minecraft:element_110", "minecraft:element_111",
                    "minecraft:element_112", "minecraft:element_113", "minecraft:element_114", "minecraft:element_115", "minecraft:element_116",
                    "minecraft:element_117", "minecraft:element_118", "minecraft:element_12", "minecraft:element_13", "minecraft:element_14",
                    "minecraft:element_15", "minecraft:element_16", "minecraft:element_17", "minecraft:element_18", "minecraft:element_19",
                    "minecraft:element_2", "minecraft:element_20", "minecraft:element_21", "minecraft:element_22", "minecraft:element_23",
                    "minecraft:element_24", "minecraft:element_25", "minecraft:element_26", "minecraft:element_27", "minecraft:element_28",
                    "minecraft:element_29", "minecraft:element_3", "minecraft:element_30", "minecraft:element_31", "minecraft:element_32",
                    "minecraft:element_33", "minecraft:element_34", "minecraft:element_35", "minecraft:element_36", "minecraft:element_37",
                    "minecraft:element_38", "minecraft:element_39", "minecraft:element_4", "minecraft:element_40", "minecraft:element_41",
                    "minecraft:element_42", "minecraft:element_43", "minecraft:element_44", "minecraft:element_45", "minecraft:element_46",
                    "minecraft:element_47", "minecraft:element_48", "minecraft:element_49", "minecraft:element_5", "minecraft:element_50",
                    "minecraft:element_51", "minecraft:element_52", "minecraft:element_53", "minecraft:element_54", "minecraft:element_55",
                    "minecraft:element_56", "minecraft:element_57", "minecraft:element_58", "minecraft:element_59", "minecraft:element_6",
                    "minecraft:element_60", "minecraft:element_61", "minecraft:element_62", "minecraft:element_63", "minecraft:element_64",
                    "minecraft:element_65", "minecraft:element_66", "minecraft:element_67", "minecraft:element_68", "minecraft:element_69",
                    "minecraft:element_7", "minecraft:element_70", "minecraft:element_71", "minecraft:element_72", "minecraft:element_73",
                    "minecraft:element_74", "minecraft:element_75", "minecraft:element_76", "minecraft:element_77", "minecraft:element_78",
                    "minecraft:element_79", "minecraft:element_8", "minecraft:element_80", "minecraft:element_81", "minecraft:element_82",
                    "minecraft:element_83", "minecraft:element_84", "minecraft:element_85", "minecraft:element_86", "minecraft:element_87",
                    "minecraft:element_88", "minecraft:element_89", "minecraft:element_9", "minecraft:element_90", "minecraft:element_91",
                    "minecraft:element_92", "minecraft:element_93", "minecraft:element_94", "minecraft:element_95", "minecraft:element_96",
                    "minecraft:element_97", "minecraft:element_98", "minecraft:element_99", "minecraft:element_constructor",
                    "minecraft:emerald_block", "minecraft:emerald_ore", "minecraft:end_brick_stairs", "minecraft:end_bricks",
                    "minecraft:end_gateway", "minecraft:end_stone", "minecraft:exposed_chiseled_copper", "minecraft:exposed_copper",
                    "minecraft:exposed_copper_bulb", "minecraft:exposed_copper_grate", "minecraft:exposed_cut_copper",
                    "minecraft:exposed_cut_copper_stairs", "minecraft:fire_coral_block", "minecraft:fletching_table", "minecraft:frosted_ice",
                    "minecraft:furnace", "minecraft:gilded_blackstone", "minecraft:glass", "minecraft:glowingobsidian", "minecraft:glowstone",
                    "minecraft:gold_block", "minecraft:gold_ore", "minecraft:granite", "minecraft:granite_stairs", "minecraft:grass_block",
                    "minecraft:gravel", "minecraft:gray_concrete", "minecraft:gray_concrete_powder", "minecraft:gray_glazed_terracotta",
                    "minecraft:gray_stained_glass", "minecraft:gray_terracotta", "minecraft:gray_wool", "minecraft:green_concrete",
                    "minecraft:green_concrete_powder", "minecraft:green_glazed_terracotta", "minecraft:green_stained_glass",
                    "minecraft:green_terracotta", "minecraft:green_wool", "minecraft:hard_black_stained_glass",
                    "minecraft:hard_blue_stained_glass", "minecraft:hard_brown_stained_glass", "minecraft:hard_cyan_stained_glass",
                    "minecraft:hard_glass", "minecraft:hard_gray_stained_glass", "minecraft:hard_green_stained_glass",
                    "minecraft:hard_light_blue_stained_glass", "minecraft:hard_light_gray_stained_glass", "minecraft:hard_lime_stained_glass",
                    "minecraft:hard_magenta_stained_glass", "minecraft:hard_orange_stained_glass", "minecraft:hard_pink_stained_glass",
                    "minecraft:hard_purple_stained_glass", "minecraft:hard_red_stained_glass", "minecraft:hard_white_stained_glass",
                    "minecraft:hard_yellow_stained_glass", "minecraft:hardened_clay", "minecraft:hay_block", "minecraft:honeycomb_block",
                    "minecraft:hopper", "minecraft:horn_coral_block", "minecraft:ice", "minecraft:infested_chiseled_stone_bricks",
                    "minecraft:infested_cobblestone", "minecraft:infested_cracked_stone_bricks", "minecraft:infested_deepslate",
                    "minecraft:infested_mossy_stone_bricks", "minecraft:infested_stone", "minecraft:infested_stone_bricks",
                    "minecraft:info_update", "minecraft:info_update2", "minecraft:invisible_bedrock", "minecraft:iron_block",
                    "minecraft:iron_ore", "minecraft:jigsaw", "minecraft:jukebox", "minecraft:jungle_leaves", "minecraft:jungle_log",
                    "minecraft:jungle_planks", "minecraft:jungle_stairs", "minecraft:jungle_wood", "minecraft:lab_table",
                    "minecraft:lapis_block", "minecraft:lapis_ore", "minecraft:light_blue_concrete", "minecraft:light_blue_concrete_powder",
                    "minecraft:light_blue_glazed_terracotta", "minecraft:light_blue_stained_glass", "minecraft:light_blue_terracotta",
                    "minecraft:light_blue_wool", "minecraft:light_gray_concrete", "minecraft:light_gray_concrete_powder",
                    "minecraft:light_gray_stained_glass", "minecraft:light_gray_terracotta", "minecraft:light_gray_wool",
                    "minecraft:lime_concrete", "minecraft:lime_concrete_powder", "minecraft:lime_glazed_terracotta",
                    "minecraft:lime_stained_glass", "minecraft:lime_terracotta", "minecraft:lime_wool", "minecraft:lit_blast_furnace",
                    "minecraft:lit_deepslate_redstone_ore", "minecraft:lit_furnace", "minecraft:lit_pumpkin", "minecraft:lit_redstone_lamp",
                    "minecraft:lit_redstone_ore", "minecraft:lit_smoker", "minecraft:lodestone", "minecraft:loom", "minecraft:magenta_concrete",
                    "minecraft:magenta_concrete_powder", "minecraft:magenta_glazed_terracotta", "minecraft:magenta_stained_glass",
                    "minecraft:magenta_terracotta", "minecraft:magenta_wool", "minecraft:magma", "minecraft:mangrove_leaves",
                    "minecraft:mangrove_log", "minecraft:mangrove_planks", "minecraft:mangrove_roots", "minecraft:mangrove_stairs",
                    "minecraft:mangrove_wood", "minecraft:material_reducer", "minecraft:melon_block", "minecraft:moss_block",
                    "minecraft:mossy_cobblestone", "minecraft:mossy_cobblestone_stairs", "minecraft:mossy_stone_brick_stairs",
                    "minecraft:mossy_stone_bricks", "minecraft:mud_brick_stairs", "minecraft:mud_bricks", "minecraft:muddy_mangrove_roots",
                    "minecraft:mushroom_stem", "minecraft:mycelium", "minecraft:nether_brick", "minecraft:nether_brick_stairs",
                    "minecraft:nether_gold_ore", "minecraft:nether_wart_block", "minecraft:netherite_block", "minecraft:netherrack",
                    "minecraft:netherreactor", "minecraft:normal_stone_stairs", "minecraft:noteblock", "minecraft:oak_leaves",
                    "minecraft:oak_log", "minecraft:oak_planks", "minecraft:oak_stairs", "minecraft:oak_wood", "minecraft:observer",
                    "minecraft:obsidian", "minecraft:ochre_froglight", "minecraft:orange_concrete", "minecraft:orange_concrete_powder",
                    "minecraft:orange_glazed_terracotta", "minecraft:orange_poplar_leaves", "minecraft:orange_stained_glass",
                    "minecraft:orange_terracotta", "minecraft:orange_wool", "minecraft:oxidized_chiseled_copper", "minecraft:oxidized_copper",
                    "minecraft:oxidized_copper_bulb", "minecraft:oxidized_copper_grate", "minecraft:oxidized_cut_copper",
                    "minecraft:oxidized_cut_copper_stairs", "minecraft:packed_ice", "minecraft:packed_mud", "minecraft:pale_moss_block",
                    "minecraft:pale_oak_leaves", "minecraft:pale_oak_log", "minecraft:pale_oak_planks", "minecraft:pale_oak_stairs",
                    "minecraft:pale_oak_wood", "minecraft:pearlescent_froglight", "minecraft:pink_concrete", "minecraft:pink_concrete_powder",
                    "minecraft:pink_glazed_terracotta", "minecraft:pink_stained_glass", "minecraft:pink_terracotta", "minecraft:pink_wool",
                    "minecraft:piston", "minecraft:podzol", "minecraft:polished_andesite", "minecraft:polished_andesite_stairs",
                    "minecraft:polished_basalt", "minecraft:polished_blackstone", "minecraft:polished_blackstone_brick_stairs",
                    "minecraft:polished_blackstone_bricks", "minecraft:polished_blackstone_stairs", "minecraft:polished_cinnabar",
                    "minecraft:polished_cinnabar_stairs", "minecraft:polished_deepslate", "minecraft:polished_deepslate_stairs",
                    "minecraft:polished_diorite", "minecraft:polished_diorite_stairs", "minecraft:polished_granite",
                    "minecraft:polished_granite_stairs", "minecraft:polished_sulfur", "minecraft:polished_sulfur_stairs",
                    "minecraft:polished_tuff", "minecraft:polished_tuff_stairs", "minecraft:poplar_log", "minecraft:poplar_planks",
                    "minecraft:poplar_stairs", "minecraft:poplar_wood", "minecraft:potent_sulfur", "minecraft:prismarine",
                    "minecraft:prismarine_bricks", "minecraft:prismarine_bricks_stairs", "minecraft:prismarine_stairs", "minecraft:pumpkin",
                    "minecraft:purple_concrete", "minecraft:purple_concrete_powder", "minecraft:purple_glazed_terracotta",
                    "minecraft:purple_stained_glass", "minecraft:purple_terracotta", "minecraft:purple_wool", "minecraft:purpur_block",
                    "minecraft:purpur_pillar", "minecraft:purpur_stairs", "minecraft:quartz_block", "minecraft:quartz_bricks",
                    "minecraft:quartz_ore", "minecraft:quartz_pillar", "minecraft:quartz_stairs", "minecraft:raw_copper_block",
                    "minecraft:raw_gold_block", "minecraft:raw_iron_block", "minecraft:red_concrete", "minecraft:red_concrete_powder",
                    "minecraft:red_glazed_terracotta", "minecraft:red_mushroom_block", "minecraft:red_nether_brick",
                    "minecraft:red_nether_brick_stairs", "minecraft:red_poplar_leaves", "minecraft:red_sand", "minecraft:red_sandstone",
                    "minecraft:red_sandstone_stairs", "minecraft:red_stained_glass", "minecraft:red_terracotta", "minecraft:red_wool",
                    "minecraft:redstone_block", "minecraft:redstone_lamp", "minecraft:redstone_ore", "minecraft:reinforced_deepslate",
                    "minecraft:repeating_command_block", "minecraft:reserved6", "minecraft:resin_block", "minecraft:resin_brick_stairs",
                    "minecraft:resin_bricks", "minecraft:respawn_anchor", "minecraft:sand", "minecraft:sandstone", "minecraft:sandstone_stairs",
                    "minecraft:sculk", "minecraft:sculk_catalyst", "minecraft:sea_lantern", "minecraft:shroomlight",
                    "minecraft:silver_glazed_terracotta", "minecraft:slime", "minecraft:smithing_table", "minecraft:smoker",
                    "minecraft:smooth_basalt", "minecraft:smooth_quartz", "minecraft:smooth_quartz_stairs", "minecraft:smooth_red_sandstone",
                    "minecraft:smooth_red_sandstone_stairs", "minecraft:smooth_sandstone", "minecraft:smooth_sandstone_stairs",
                    "minecraft:smooth_stone", "minecraft:snow", "minecraft:soul_soil", "minecraft:sponge", "minecraft:spruce_leaves",
                    "minecraft:spruce_log", "minecraft:spruce_planks", "minecraft:spruce_stairs", "minecraft:spruce_wood",
                    "minecraft:sticky_piston", "minecraft:stone", "minecraft:stone_brick_stairs", "minecraft:stone_bricks",
                    "minecraft:stone_stairs", "minecraft:stonecutter", "minecraft:stripped_acacia_log", "minecraft:stripped_acacia_wood",
                    "minecraft:stripped_bamboo_block", "minecraft:stripped_birch_log", "minecraft:stripped_birch_wood",
                    "minecraft:stripped_cherry_log", "minecraft:stripped_cherry_wood", "minecraft:stripped_crimson_hyphae",
                    "minecraft:stripped_crimson_stem", "minecraft:stripped_dark_oak_log", "minecraft:stripped_dark_oak_wood",
                    "minecraft:stripped_jungle_log", "minecraft:stripped_jungle_wood", "minecraft:stripped_mangrove_log",
                    "minecraft:stripped_mangrove_wood", "minecraft:stripped_oak_log", "minecraft:stripped_oak_wood",
                    "minecraft:stripped_pale_oak_log", "minecraft:stripped_pale_oak_wood", "minecraft:stripped_poplar_log",
                    "minecraft:stripped_poplar_wood", "minecraft:stripped_spruce_log", "minecraft:stripped_spruce_wood",
                    "minecraft:stripped_warped_hyphae", "minecraft:stripped_warped_stem", "minecraft:structure_block", "minecraft:sulfur",
                    "minecraft:sulfur_brick_stairs", "minecraft:sulfur_bricks", "minecraft:sulfur_stairs", "minecraft:suspicious_gravel",
                    "minecraft:suspicious_sand", "minecraft:target", "minecraft:tinted_glass", "minecraft:tnt", "minecraft:tube_coral_block",
                    "minecraft:tuff", "minecraft:tuff_brick_stairs", "minecraft:tuff_bricks", "minecraft:tuff_stairs",
                    "minecraft:underwater_tnt", "minecraft:unknown", "minecraft:vault", "minecraft:verdant_froglight",
                    "minecraft:warped_hyphae", "minecraft:warped_nylium", "minecraft:warped_planks", "minecraft:warped_stairs",
                    "minecraft:warped_stem", "minecraft:warped_wart_block", "minecraft:waxed_chiseled_copper", "minecraft:waxed_copper",
                    "minecraft:waxed_copper_bulb", "minecraft:waxed_copper_grate", "minecraft:waxed_cut_copper",
                    "minecraft:waxed_cut_copper_stairs", "minecraft:waxed_exposed_chiseled_copper", "minecraft:waxed_exposed_copper",
                    "minecraft:waxed_exposed_copper_bulb", "minecraft:waxed_exposed_copper_grate", "minecraft:waxed_exposed_cut_copper",
                    "minecraft:waxed_exposed_cut_copper_stairs", "minecraft:waxed_oxidized_chiseled_copper", "minecraft:waxed_oxidized_copper",
                    "minecraft:waxed_oxidized_copper_bulb", "minecraft:waxed_oxidized_copper_grate", "minecraft:waxed_oxidized_cut_copper",
                    "minecraft:waxed_oxidized_cut_copper_stairs", "minecraft:waxed_weathered_chiseled_copper",
                    "minecraft:waxed_weathered_copper", "minecraft:waxed_weathered_copper_bulb", "minecraft:waxed_weathered_copper_grate",
                    "minecraft:waxed_weathered_cut_copper", "minecraft:waxed_weathered_cut_copper_stairs",
                    "minecraft:weathered_chiseled_copper", "minecraft:weathered_copper", "minecraft:weathered_copper_bulb",
                    "minecraft:weathered_copper_grate", "minecraft:weathered_cut_copper", "minecraft:weathered_cut_copper_stairs",
                    "minecraft:wet_sponge", "minecraft:white_concrete", "minecraft:white_concrete_powder", "minecraft:white_glazed_terracotta",
                    "minecraft:white_stained_glass", "minecraft:white_terracotta", "minecraft:white_wool", "minecraft:yellow_concrete",
                    "minecraft:yellow_concrete_powder", "minecraft:yellow_glazed_terracotta", "minecraft:yellow_poplar_leaves",
                    "minecraft:yellow_stained_glass", "minecraft:yellow_terracotta", "minecraft:yellow_wool" -> FULL;
            case "minecraft:campfire", "minecraft:soul_campfire" -> CAMPFIRE;
            case "minecraft:copper_golem_statue", "minecraft:exposed_copper_golem_statue", "minecraft:oxidized_copper_golem_statue",
                    "minecraft:waxed_copper_golem_statue", "minecraft:waxed_exposed_copper_golem_statue",
                    "minecraft:waxed_oxidized_copper_golem_statue", "minecraft:waxed_weathered_copper_golem_statue",
                    "minecraft:weathered_copper_golem_statue" -> GOLEM_STATUE;
            case "minecraft:turtle_egg" -> TURTLE_EGG;
            case "minecraft:end_portal", "minecraft:straw_bed" -> QUARTER;
            case "minecraft:bed", "minecraft:stonecutter_block" -> BED;
            case "minecraft:conduit", "minecraft:heavy_core" -> HEAVY_CORE;
            case "minecraft:chest", "minecraft:copper_chest", "minecraft:ender_chest", "minecraft:exposed_copper_chest",
                    "minecraft:oxidized_copper_chest", "minecraft:trapped_chest", "minecraft:waxed_copper_chest",
                    "minecraft:waxed_exposed_copper_chest", "minecraft:waxed_oxidized_copper_chest", "minecraft:waxed_weathered_copper_chest",
                    "minecraft:weathered_copper_chest" -> CHEST;
            case "minecraft:sniffer_egg" -> SNIFFER_EGG;
            case "minecraft:lectern" -> LECTERN;
            case "minecraft:enchanting_table" -> ENCHANTING_TABLE;
            case "minecraft:decorated_pot" -> DECORATED_POT;
            case "minecraft:powered_comparator", "minecraft:powered_repeater", "minecraft:unpowered_comparator", "minecraft:unpowered_repeater" -> REDSTONE_DEVICE;
            case "minecraft:end_portal_frame" -> END_PORTAL_FRAME;
            case "minecraft:calibrated_sculk_sensor", "minecraft:sculk_sensor", "minecraft:sculk_shrieker" -> SCULK;
            case "minecraft:daylight_detector", "minecraft:daylight_detector_inverted" -> DAYLIGHT_DETECTOR;
            case "minecraft:dried_ghast" -> DRIED_GHAST;
            case "minecraft:flower_pot" -> FLOWER_POT;
            default -> SlabGeometry.forState(identifier, properties);
        };
    }

    private static NativeBlockGeometry geometry(final float minX, final float minY, final float minZ,
                                                final float maxX, final float maxY, final float maxZ) {
        return new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(minX, minY, minZ, maxX, maxY, maxZ)), CustomBlockOffset.NONE);
    }

}
