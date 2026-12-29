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
package net.pistonmaster.stackanvil.particles;

import org.junit.jupiter.api.Test;
import org.joml.Vector3f;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ParticleContactsTest {
    @Test
    void sweepReflectsNormalVelocityAndSlowsTangent() {
        var velocity = new Vector3f(2, -2, 0);
        var end = new Vector3f(.5F, .8F, .5F);
        int axis = ParticleContacts.resolve(new Vector3f(.5F, 1.2F, .5F), end, velocity, new Vector3f(),
                500_000_000L, 1, .05F, .5F, (x, y, z) -> x == 0 && y == 0 && z == 0
                        ? List.of(new ParticleCollision.Box(0, 0, 0, 1, 1, 1)) : List.of());
        assertEquals(1, axis);
        assertEquals(1.5F, velocity.x, .0001F);
        assertTrue(velocity.y > 0);
    }
}
