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
package net.pistonmaster.stackanvil.camera;

import org.junit.jupiter.api.Test;

import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

import static org.junit.jupiter.api.Assertions.*;

final class CameraSurfaceTest {
    @Test
    void hitsTheExitFaceOnlyWhenTheSegmentLeavesTheBlock() {
        final var box = new CameraRaycast.Box(0, 0, 0, 1, 1, 1);
        final var start = new Vector(.5F, .5F, .5F);
        assertNull(box.intersect(0, 0, 0, start, new Vector(.75F, .5F, .5F)));
        assertEquals(5, box.intersect(0, 0, 0, start, new Vector(2, .5F, .5F)).face());
    }
}
