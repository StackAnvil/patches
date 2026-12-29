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

/** Native separated-axis contact clipping and bounded ActorMove overlap recovery. */
public final class CollisionContact {

    private static final float CONTACT_EPSILON = 0.000001F;

    private CollisionContact() {
    }

    /**
     * Resolves Y, X, then Z using native float stores when an overlap fits the supplied per-axis allowance at the
     * start of any pass, including one that an earlier pass leaves just inside a face. Returns null otherwise so a
     * caller can retain its ordinary contact path and its precise face boundaries.
     */
    public static MotionVector recover(final Box body, final MotionVector requested, final List<Box> obstacles,
                                     final MotionVector allowance) {
        boolean recovered = false;
        Box moving = body;
        MotionVector result = MotionVector.ZERO;
        for (final int axis : new int[]{1, 0, 2}) {
            MotionVector motion = with(MotionVector.ZERO, axis, component(requested, axis));
            // Native 0x14332bb10 visits the captured collider vector backwards on every axis pass.
            for (int i = obstacles.size() - 1; i >= 0; i--) {
                final Box obstacle = obstacles.get(i);
                final Overlap overlap = overlap(obstacle, moving);
                if (overlap == null || overlap.depth > component(allowance, overlap.axis)) {
                    motion = clip(obstacle, moving, motion);
                } else {
                    recovered = true;
                    final float current = component(motion, overlap.axis);
                    motion = with(motion, overlap.axis, overlap.amount > 0F
                            ? Math.max(current, overlap.amount) : Math.min(current, overlap.amount));
                }
            }
            result = new MotionVector(result.x() + motion.x(), result.y() + motion.y(), result.z() + motion.z());
            moving = new Box(moving.minX + motion.x(), moving.minY + motion.y(), moving.minZ + motion.z(),
                    moving.maxX + motion.x(), moving.maxY + motion.y(), moving.maxZ + motion.z());
        }
        return recovered ? result : null;
    }

    private static Overlap overlap(final Box obstacle, final Box moving) {
        int selectedAxis = -1;
        float depth = Float.MAX_VALUE;
        float amount = 0F;
        for (int axis = 0; axis < 3; axis++) {
            if (obstacle.max(axis) <= obstacle.min(axis)) {
                return null;
            }
            final float lower = contactDistance(moving.max(axis) - obstacle.min(axis));
            final float upper = contactDistance(obstacle.max(axis) - moving.min(axis));
            if (lower <= 0F || upper <= 0F) {
                return null;
            }
            final float candidate = Math.min(lower, upper);
            // Equal axis depths prefer X, then Y, then Z. Equal opposing faces prefer the positive side.
            if (candidate < depth) {
                selectedAxis = axis;
                depth = candidate;
                amount = upper <= lower ? upper : -lower;
            }
        }
        return new Overlap(selectedAxis, depth, amount);
    }

    private static float component(final MotionVector vector, final int axis) {
        return switch (axis) {
            case 0 -> vector.x();
            case 1 -> vector.y();
            default -> vector.z();
        };
    }

    private static MotionVector with(final MotionVector vector, final int axis, final float value) {
        return switch (axis) {
            case 0 -> new MotionVector(value, vector.y(), vector.z());
            case 1 -> new MotionVector(vector.x(), value, vector.z());
            default -> new MotionVector(vector.x(), vector.y(), value);
        };
    }

    public static MotionVector clip(final Box obstacle, final Box moving, final MotionVector requested) {
        int separatedAxis = -1;
        float gap = 0F;
        float direction = 0F;
        for (int axis = 0; axis < 3; axis++) {
            if (obstacle.max(axis) <= obstacle.min(axis)) {
                return requested;
            }
            final float lower = contactDistance(moving.max(axis) - obstacle.min(axis));
            final float upper = contactDistance(obstacle.max(axis) - moving.min(axis));
            if (lower <= 0F || upper <= 0F) {
                if (separatedAxis != -1) {
                    return requested;
                }
                separatedAxis = axis;
                gap = lower <= 0F ? lower : upper;
                direction = lower <= 0F ? -1F : 1F;
            }
        }
        if (separatedAxis == -1) {
            return requested;
        }
        final float speed = switch (separatedAxis) {
            case 0 -> requested.x();
            case 1 -> requested.y();
            default -> requested.z();
        };
        if (gap - speed * direction <= 0F) {
            return requested;
        }
        final float clipped = gap * direction;
        return switch (separatedAxis) {
            case 0 -> new MotionVector(clipped, requested.y(), requested.z());
            case 1 -> new MotionVector(requested.x(), clipped, requested.z());
            default -> new MotionVector(requested.x(), requested.y(), clipped);
        };
    }

    private static float contactDistance(final float distance) {
        return Math.abs(distance) > CONTACT_EPSILON ? distance : 0F;
    }

    private record Overlap(int axis, float depth, float amount) { }

    public record Box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {

        private float min(final int axis) {
            return switch (axis) {
                case 0 -> this.minX;
                case 1 -> this.minY;
                default -> this.minZ;
            };
        }

        private float max(final int axis) {
            return switch (axis) {
                case 0 -> this.maxX;
                case 1 -> this.maxY;
                default -> this.maxZ;
            };
        }

    }

}
