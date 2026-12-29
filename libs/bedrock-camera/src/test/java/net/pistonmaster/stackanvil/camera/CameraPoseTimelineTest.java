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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraPoseTimelineTest {

    @Test
    void yawCrossesBoundaryAndRenderingFieldsChangeAtEndpoint() {
        final var timeline = new CameraPoseTimeline();
        final var from = CameraPose.fromDegrees(CameraPose.Vector.ZERO, 0, 170, 1, 1);
        final var to = CameraPose.fromDegrees(new CameraPose.Vector(10, 0, 0), 0, -170, 1, 4);
        timeline.begin(from, 2, CameraEase.LINEAR);
        final var halfway = timeline.advance(1, to, null);
        assertEquals(5, halfway.position().x(), .00001F);
        assertEquals(1, halfway.renderingMode());
        final float yaw = 180 - halfway.orientation().angles().y() / CameraPose.DEGREES;
        assertEquals(180, yaw, .0001F);
        assertEquals(to, timeline.advance(1, to, null));
        assertFalse(timeline.blending());
    }

    @Test
    void interruptUsesRenderedPoseAndPreservesOvershoot() {
        final var timeline = new CameraPoseTimeline();
        final var from = CameraPose.fromDegrees(CameraPose.Vector.ZERO, 0, 0, 1, 1);
        final var to = CameraPose.fromDegrees(new CameraPose.Vector(10, 0, 0), 0, 0, 1, 4);
        timeline.begin(from, 2, CameraEase.OUT_BACK);
        final var overshoot = timeline.advance(1, to, null);
        assertTrue(overshoot.position().x() > 10);
        timeline.begin(overshoot, 1, CameraEase.LINEAR);
        assertEquals(overshoot.position(), timeline.advance(0, from, null).position());
        assertEquals(
                overshoot.position().x() / 2,
                timeline.advance(.5F, from, null).position().x(),
                .00001F);
        assertEquals(from, timeline.advance(.5F, from, null));
    }
}
