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

import org.junit.jupiter.api.Test;

import java.util.List;
import org.joml.Vector3f;

import static org.junit.jupiter.api.Assertions.*;

class ParticleRuntimeTest {

    @Test
    void aFastParticleBouncesOnTheFirstFaceItCrosses() {
        var end = new Vector3f(4, 0, 0);
        var velocity = new Vector3f(end);
        var collision = new ParticleCollision(0, .5F);
        assertEquals(0, collision.sweep(new Vector3f(), end, velocity, List.of(
                new ParticleCollision.Box(3, -1, -1, 4, 1, 1),
                new ParticleCollision.Box(1, -1, -1, 2, 1, 1))));
        assertEquals(1F, end.x, .001F);
        assertEquals(-2F, velocity.x);
    }

    @Test
    void linearNodesInterpolateInsideTheAuthoredRange() {
        var curve = ParticleCurves.<Float>simple("linear", time -> time, ignored -> 2F,
                List.of(ignored -> 1F, ignored -> 3F));
        assertEquals(1.5F, curve.sample(.5F));
    }
}
