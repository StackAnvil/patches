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

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MovementCollisionQueryTest {

    @Test
    void reusesOnlyStrictlyInsideTheNativeSquaredPositionLimit() {
        assertTrue(MovementCollisionQuery.reuses(MotionVector.ZERO, MotionVector.ZERO));
        assertTrue(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(Math.nextDown(2F), 0F, 0F)));
        assertFalse(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(2F, 0F, 0F)));
        assertFalse(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(-2F, 0F, 0F)));
        assertTrue(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(1F, 1F, 1F)));
        assertFalse(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(1.5F, 1.5F, 0F)));
        assertFalse(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(Float.NaN, 0F, 0F)));
        assertFalse(MovementCollisionQuery.reuses(MotionVector.ZERO, new MotionVector(Float.POSITIVE_INFINITY, 0F, 0F)));
    }

    @Test
    void capsTheWholeMotionVectorBeforeBuildingStepAndLowerInsetBounds() {
        final MotionVector motion = new MotionVector(12F, 0F, 16F);
        assertEquals(new MotionVector(9.6F, 0F, 12.8F), MovementCollisionQuery.cap(motion));
        final MotionVector boundary = new MotionVector(16F, 0F, 0F);
        assertSame(boundary, MovementCollisionQuery.cap(boundary));
        final var body = new CollisionContact.Box(0F, 0F, 0F, 0.6F, 1.8F, 0.6F);
        final var query = MovementCollisionQuery.bounds(body, new MotionVector(1F, -0.08F, 0F), 0.6F);
        assertEquals(new CollisionContact.Box(0F, -0.606F, 0F, 1.6F, 2.4F, 0.6F), query);
        assertTrue(MovementCollisionQuery.contains(query, body));
    }

    @Test
    void leavesContainedQueriesAloneAndFetchesDisjointRegionsOnce() {
        final var query = new CollisionContact.Box(-1F, -1F, -1F, 1F, 1F, 1F);
        assertTrue(MovementCollisionQuery.missing(query, query).isEmpty());
        assertEquals(List.of(query), MovementCollisionQuery.missing(query, null));
        assertEquals(List.of(query), MovementCollisionQuery.missing(query,
                new CollisionContact.Box(1F, -1F, -1F, 3F, 1F, 1F)));
        final var half = new CollisionContact.Box(0F, 0F, 0F, 0.5F, 1F, 1F);
        final var whole = new CollisionContact.Box(0F, 0F, 0F, 1F, 1F, 1F);
        final var missing = MovementCollisionQuery.missing(whole, half);
        assertEquals(1, missing.size());
        assertEquals(new CollisionContact.Box(0.50001F, 0.00001F, 0.00001F, 1F, 1F, 1F), missing.getFirst());
    }

}
