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
package net.pistonmaster.stackanvil.blocks;

import org.junit.jupiter.api.Test;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class NeighborShapesTest {
    @Test
    void woodFenceConnectsToPerpendicularGateButNotNetherBrick() {
        var fence = new NeighborShapes.BlockState("oak_fence", Map.of());
        var gate = new NeighborShapes.BlockState("oak_fence_gate", Map.of("facing", "north"));
        var brick = new NeighborShapes.BlockState("nether_brick_fence", Map.of());
        var result = NeighborShapes.shape(new NeighborShapes.BlockPosition(0, 0, 0), fence,
                pos -> pos.x() == 1 ? gate : brick, state -> true);
        assertEquals("true", result.properties().get("east"));
        assertEquals("false", result.properties().get("west"));
    }
}
