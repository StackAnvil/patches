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

package net.pistonmaster.stackanvil.assets;

import java.util.List;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class VanillaPacksTest {
    @Test
    void ordersVersionsNumericallyAndEvictsLeastRecentlyUsedViews() {
        assertTrue(VanillaPacks.PACK_ORDER.compare("vanilla_1.9", "vanilla_1.10") < 0);
        final var cache = new VanillaPacks.Cache<Integer, String>(2);
        cache.put(1, "base");
        cache.put(2, "second");
        assertEquals("base", cache.get(1));
        cache.put(3, "third");
        assertNull(cache.get(2));
        assertEquals("base", cache.get(1));
    }

    @Test
    void lastLayerWins() {
        final var layers = List.of(Map.of("a", "base"), Map.of("a", "override"));
        assertEquals("override", VanillaPacks.resolve(layers, "a", Map::get));
    }
}
