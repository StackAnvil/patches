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
package net.pistonmaster.stackanvil.cooking;

import java.util.function.BooleanSupplier;

/** The server owns fuel consumption and cooking progress. */
public final class FurnacePlacement {
    private FurnacePlacement() {}

    public static boolean fuel(String identifier, int amount, BooleanSupplier isFuel) {
        if ("minecraft:bucket".equals(identifier)) return amount == 1;
        return identifier != null && isFuel.getAsBoolean();
    }

    /** Return the target input count, or zero when no complete batch fits. */
    public static int target(int required, int current, int total, int maximum, boolean fill) {
        if (required < 1 || required > 255 || current < 0 || current > 255 || total < current || maximum < 1) return 0;
        final int batches = fill ? total / required : current / required + 1;
        final int target = Math.min(Math.min(255, maximum) / required, batches) * required;
        return target < current || target > total ? 0 : target;
    }
}
