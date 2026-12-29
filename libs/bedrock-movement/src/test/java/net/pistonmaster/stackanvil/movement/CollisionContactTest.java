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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class CollisionContactTest {

    @Test
    void recoversTheCapturedOverlapBeforeTheRequestedAxes() {
        // Original 1.26.60.5 ActorMove instructions, using the observed local-player allowance.
        final CollisionContact.Box body = new CollisionContact.Box(0.405F, 65F, 0.2F, 1.005F, 66.8F, 0.8F);
        final List<CollisionContact.Box> obstacles = List.of(
                new CollisionContact.Box(0F, 64F, 0F, 1F, 65F, 1F),
                new CollisionContact.Box(1F, 65F, 0F, 2F, 67F, 1F));
        final MotionVector result = CollisionContact.recover(body, new MotionVector(0F, -0.0784F, 0F), obstacles,
                new MotionVector(0.01F, 0.01F, 0.01F));
        assertEquals(new MotionVector(Float.intBitsToFloat(0xBBA3D700), 0F, 0F), result);
    }

    @Test
    void retainsRecoveryWhenMovingAwayFromTheWall() {
        final CollisionContact.Box body = new CollisionContact.Box(0F, 0F, 0F, 0.6F, 1.8F, 0.6F);
        final List<CollisionContact.Box> obstacles = List.of(new CollisionContact.Box(0.595F, -1F, -1F, 1.5F, 3F, 1.5F));
        final MotionVector result = CollisionContact.recover(body, new MotionVector(-0.1F, 0F, 0F), obstacles,
                new MotionVector(0.01F, 0.01F, 0.01F));
        // The zero Y pass first recovers X; the X pass then adds the movement away.
        assertEquals(new MotionVector(Float.intBitsToFloat(0xBDD70A3D), 0F, 0F), result);
    }

    @Test
    void snapsOntoTheFaceThatAnEarlierPassLeavesJustInside() {
        // Original 1.26.60.5 ActorMove: a body pushed out of a stone column ends its X pass 7.6E-6 inside the face.
        final CollisionContact.Box body = new CollisionContact.Box(Float.intBitsToFloat(0x420A0002), 121F, 10.3F,
                Float.intBitsToFloat(0x420C6668), 122.8F, 10.9F);
        final List<CollisionContact.Box> obstacles = List.of(
                new CollisionContact.Box(34F, 120F, 10F, 35F, 121F, 11F),
                new CollisionContact.Box(35F, 120F, 10F, 36F, 121F, 11F),
                new CollisionContact.Box(35F, 121F, 10F, 36F, 122F, 11F),
                new CollisionContact.Box(35F, 122F, 10F, 36F, 123F, 11F));
        final MotionVector result = CollisionContact.recover(body, new MotionVector(-0.1F, -0.0784F, 0F), obstacles,
                new MotionVector(0.01F, 0.01F, 0.01F));
        assertEquals(new MotionVector(Float.intBitsToFloat(0xBDCCD0CD), 0F, 0F), result);
    }

    @Test
    void keepsDeepOverlapAndSeparatedBodiesOnTheOrdinaryContactPath() {
        final CollisionContact.Box body = new CollisionContact.Box(0F, 0F, 0F, 0.6F, 1.8F, 0.6F);
        final MotionVector allowance = new MotionVector(0.01F, 0.01F, 0.01F);
        assertNull(CollisionContact.recover(body, MotionVector.ZERO,
                List.of(new CollisionContact.Box(0.5899F, -1F, -1F, 1.5F, 3F, 1.5F)), allowance));
        assertNull(CollisionContact.recover(body, new MotionVector(0.5F, 0F, 0F),
                List.of(new CollisionContact.Box(1F, -1F, -1F, 2F, 3F, 2F)), allowance));
        assertNull(CollisionContact.recover(body, MotionVector.ZERO,
                List.of(new CollisionContact.Box(0.595F, -1F, -1F, 1.5F, 3F, 1.5F)), MotionVector.ZERO));
    }

    @Test
    void clipsEveryFaceAndPreservesTangentialMotion() {
        final CollisionContact.Box body = new CollisionContact.Box(0F, 0F, 0F, 1F, 1F, 1F);
        final CollisionContact.Box[] obstacles = {
            new CollisionContact.Box(1.25F, 0F, 0F, 2F, 1F, 1F),
            new CollisionContact.Box(-1F, 0F, 0F, -0.25F, 1F, 1F),
            new CollisionContact.Box(0F, 1.25F, 0F, 1F, 2F, 1F),
            new CollisionContact.Box(0F, -1F, 0F, 1F, -0.25F, 1F),
            new CollisionContact.Box(0F, 0F, 1.25F, 1F, 1F, 2F),
            new CollisionContact.Box(0F, 0F, -1F, 1F, 1F, -0.25F)
        };
        for (int face = 0; face < obstacles.length; face++) {
            final float speed = face % 2 == 0 ? 0.75F : -0.75F;
            final int axis = face / 2;
            final MotionVector requested = new MotionVector(axis == 0 ? speed : 0.1F, axis == 1 ? speed : 0.2F, axis == 2 ? speed : 0.3F);
            final MotionVector expected = new MotionVector(axis == 0 ? speed / 3F : requested.x(), axis == 1 ? speed / 3F : requested.y(), axis == 2 ? speed / 3F : requested.z());
            assertEquals(expected, CollisionContact.clip(obstacles[face], body, requested));
            final MotionVector away = new MotionVector(-requested.x(), -requested.y(), -requested.z());
            assertSame(away, CollisionContact.clip(obstacles[face], body, away));
        }
    }

    @Test
    void snapsBothSidesOfTheNativeContactThreshold() {
        final CollisionContact.Box wall = new CollisionContact.Box(0F, 0F, 0F, 1F, 1F, 1F);
        final MotionVector toward = new MotionVector(0.014F, 0F, 0F);
        for (final float depth : new float[]{-0.000001F, -Math.nextDown(0.000001F), 0F, Math.nextDown(0.000001F), 0.000001F}) {
            final CollisionContact.Box body = new CollisionContact.Box(-1F, 0.1F, 0.1F, depth, 0.9F, 0.9F);
            assertEquals(0x80000000, Float.floatToRawIntBits(CollisionContact.clip(wall, body, toward).x()));
        }
        final float outside = Math.nextUp(0.000001F);
        assertEquals(outside, CollisionContact.clip(wall, new CollisionContact.Box(-1F, 0.1F, 0.1F, -outside, 0.9F, 0.9F), toward).x());
        assertSame(toward, CollisionContact.clip(wall, new CollisionContact.Box(-1F, 0.1F, 0.1F, outside, 0.9F, 0.9F), toward));
    }

    @Test
    void leavesCornersDegenerateObstaclesAndDeepOverlapToTheActorSolver() {
        final CollisionContact.Box body = new CollisionContact.Box(0F, 0F, 0F, 1F, 1F, 1F);
        final MotionVector requested = new MotionVector(0.5F, -0F, 0.5F);
        assertSame(requested, CollisionContact.clip(new CollisionContact.Box(1F, 0F, 1F, 2F, 1F, 2F), body, requested));
        assertSame(requested, CollisionContact.clip(new CollisionContact.Box(1F, 0F, 0F, 1F, 1F, 1F), body, requested));
        assertSame(requested, CollisionContact.clip(new CollisionContact.Box(0.5F, 0.5F, 0.5F, 2F, 2F, 2F), body, requested));
    }

}
