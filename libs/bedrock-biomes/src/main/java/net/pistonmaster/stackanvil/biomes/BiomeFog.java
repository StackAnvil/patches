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
package net.pistonmaster.stackanvil.biomes;

import java.util.Map;
import java.util.List;
import java.util.HashMap;
import java.util.function.Function;

public final class BiomeFog {

    private BiomeFog() {
    }

    public static <B> Map<String, List<String>> bindings(Iterable<B> biomes, Function<B, String> name,
                                                        Function<B, String> fog, Map<String, List<String>> legacyFog) {
        final Map<String, List<String>> bindings = new HashMap<>();
        for (B biome : biomes) {
            String binding = fog.apply(biome);
            if (binding != null) {
                bindings.put(name.apply(biome), List.of(binding));
            }
        }
        // Native legacy fog bindings override modern biome fog, independent of pack order.
        bindings.putAll(legacyFog);
        return Map.copyOf(bindings);
    }
}
