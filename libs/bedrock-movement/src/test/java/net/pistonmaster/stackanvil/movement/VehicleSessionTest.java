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
package net.pistonmaster.stackanvil.movement;

import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.*;

class VehicleSessionTest {

    @Test
    void staleEpochsAndLateDisconnectsCannotReplaceTheActiveVehicle() {
        record Context(int epoch, String mount) {}
        var state = new VehicleSession<Object, Context>(Context::epoch, Context::mount);
        var first = new Object();
        var second = new Object();
        state.begin(first);
        assertTrue(state.accept(first, new Context(5, "boat")));
        state.sampled(42);
        assertFalse(state.canSample(42));
        assertFalse(state.accept(first, new Context(4, "horse")));
        assertEquals("boat", state.context(first).mount());
        state.begin(second);
        state.accept(second, new Context(1, "horse"));
        state.end(first);
        assertTrue(state.canSample(1));
        assertEquals("horse", state.context(second).mount());
    }
}
