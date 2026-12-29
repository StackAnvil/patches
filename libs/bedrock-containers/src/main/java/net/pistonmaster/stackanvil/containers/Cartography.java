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

public final class Cartography {

    private Cartography() {
    }

    public static int priority(final String identifier) {
        return switch (identifier) {
            case "minecraft:filled_map" -> 4;
            case "minecraft:empty_map" -> 3;
            case "minecraft:paper" -> 2;
            case "minecraft:compass", "minecraft:glass_pane" -> 1;
            case null, default -> 0;
        };
    }

    public enum Action { CLONE, EXTEND, LOCK, LOCATOR }

    public static Action action(boolean filled, String additionalName, BooleanSupplier extendable,
                                BooleanSupplier lockable, BooleanSupplier hasLocator) {
        if ("minecraft:empty_map".equals(additionalName) && filled) return Action.CLONE;
        if ("minecraft:paper".equals(additionalName) && filled && extendable.getAsBoolean()) return Action.EXTEND;
        if ("minecraft:glass_pane".equals(additionalName) && filled && lockable.getAsBoolean()) return Action.LOCK;
        if ("minecraft:compass".equals(additionalName) && !hasLocator.getAsBoolean()) return Action.LOCATOR;
        return null;
    }
}
