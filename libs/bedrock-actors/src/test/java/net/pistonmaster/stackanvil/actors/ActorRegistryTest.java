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
package net.pistonmaster.stackanvil.actors;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class ActorRegistryTest {
    @Test
    void reusingRuntimeIdRetiresOnlyPreviousLifetime() {
        var retired = new ArrayList<UUID>();
        var registry = new ActorRegistry<ActorRegistry.Identity>(value -> value, retired::add);
        var old = UUID.randomUUID();
        var current = UUID.randomUUID();
        var first = new ActorRegistry.Identity(UUID.randomUUID(), 42, 12L, false);
        var second = new ActorRegistry.Identity(UUID.randomUUID(), 42, 13L, false);
        registry.put(old, first);
        registry.put(current, second);
        registry.remove(current, first.lifetime());
        assertSame(second, registry.getByRuntimeId(42));
        assertNull(registry.uuidByUniqueId(12));
        assertEquals(List.of(old), retired);
    }
}
