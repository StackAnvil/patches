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
package net.pistonmaster.stackanvil.containers;

import java.util.function.BooleanSupplier;

public final class FurnaceSlots {

    private FurnaceSlots() {
    }

    /** Check the fuel slot after the host has applied stack and container limits. */
    public static boolean fuel(String identifier, int amount, BooleanSupplier isFuel) {
        if ("minecraft:bucket".equals(identifier)) return amount == 1;
        return identifier != null && isFuel.getAsBoolean();
    }

    public static short translateContainerData(final int containerData) {
        return switch (containerData) {
            case 0 -> 2; // Progress arrow
            case 1 -> 0; // Fuel progress
            case 2 -> 1; // Max fuel progress
            // Bedrock property 3 is stored experience. Java property 3 is the cook duration.
            default -> -1; // Unknown
        };
    }
}
