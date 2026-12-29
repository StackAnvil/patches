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

package net.pistonmaster.stackanvil.particles;

import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

/** The shared population can change during creation events. Recheck it before each birth. */
public final class EmitterBatch {
    private EmitterBatch() {}

    @FunctionalInterface
    public interface Variable {
        void set(String name, float value);
    }

    public static void randomize(Variable environment, RandomGenerator random) {
        for (int i = 1; i <= 4; i++) environment.set("emitter_random_" + i, random.nextFloat());
    }

    public static void emit(int requested, int maximum, int live, IntSupplier available, Runnable birth) {
        final int room = Math.min(Math.max(0, available.getAsInt()), maximum - live);
        for (int index = 0; index < Math.min(requested, room); index++) {
            if (available.getAsInt() <= 0) break;
            birth.run();
        }
    }
}
