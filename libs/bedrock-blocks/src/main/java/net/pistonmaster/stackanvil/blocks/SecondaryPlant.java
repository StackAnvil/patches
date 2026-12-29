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

/** Plants observed in the secondary layer beneath a native snow layer. */
public enum SecondaryPlant {

    SHORT_GRASS,
    FERN,
    FIREFLY_BUSH,
    BUSH;

    public static SecondaryPlant fromIdentifier(final String identifier) {
        return switch (identifier) {
            case "minecraft:short_grass" -> SHORT_GRASS;
            case "minecraft:fern" -> FERN;
            case "minecraft:firefly_bush" -> FIREFLY_BUSH;
            case "minecraft:bush" -> BUSH;
            default -> null;
        };
    }

    public static boolean validLayer(String primary, String secondary, boolean duplicate) {
        return secondary != null && fromIdentifier(secondary) != null && (duplicate || "minecraft:snow_layer".equals(primary));
    }

}
