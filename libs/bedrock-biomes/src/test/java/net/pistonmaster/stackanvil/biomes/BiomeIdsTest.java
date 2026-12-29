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

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class BiomeIdsTest {
    @Test
    void duplicateCustomIdsPreserveTheOriginalRegistration() {
        var ids = new BiomeIds.Registry();
        BiomeIds.Errors errors = (key, values) -> new IllegalArgumentException(key);
        ids.add("pack:first", 30001, errors);
        assertThrows(IllegalArgumentException.class, () -> ids.add("pack:second", 30001, errors));
        assertEquals("pack:first", ids.entries().get(30001));
        assertThrows(IllegalArgumentException.class, () -> ids.add("pack:third", BiomeIds.NO_ID, errors));
        assertEquals(0x47D033, VegetationColor.GRASS.color(2, 1));
        assertEquals(List.of("legacy"), BiomeFog.bindings(List.of("a"), n -> n, n -> "modern",
                Map.of("a", List.of("legacy"))).get("a"));
    }
}
