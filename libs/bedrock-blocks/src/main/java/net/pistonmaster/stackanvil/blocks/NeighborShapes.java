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

import java.util.HashMap;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

public final class NeighborShapes {

    public record BlockPosition(int x, int y, int z) {}

    public record BlockState(String namespace, String identifier, Map<String, String> properties) {
        public BlockState {
            properties = Map.copyOf(properties);
        }

        public BlockState(String identifier, Map<String, String> properties) {
            this("minecraft", identifier, properties);
        }

        public String namespacedIdentifier() { return namespace + ":" + identifier; }
        public boolean hasProperty(String key, String value) { return value.equals(properties.get(key)); }
        public BlockState withProperty(String key, String value) { return withProperties(Map.of(key, value)); }
        public BlockState withProperties(Map<String, String> changes) {
            var values = new HashMap<>(properties);
            values.putAll(changes);
            return new BlockState(namespace, identifier, values);
        }
    }

    private static final BlockState KELP_PLANT = new BlockState("kelp_plant", Map.of());
    private static final BlockState TWISTING_VINES_PLANT = new BlockState("twisting_vines_plant", Map.of());
    private static final BlockState WEEPING_VINES_PLANT = new BlockState("weeping_vines_plant", Map.of());

    private NeighborShapes() {
    }

    public static boolean isConnected(final BlockState state) {
        return connectsHorizontally(state) || plantBody(state) != null || isGrassBlock(state) || isCampfire(state);
    }

    public static boolean connectsHorizontally(final BlockState state) {
        return isFence(state) || isStairs(state);
    }

    public static BlockState shape(final BlockPosition position, final BlockState state,
            final Function<BlockPosition, BlockState> blockAt, final Predicate<BlockState> fullBlock) {
        if (isFence(state)) {
            return state.withProperties(Map.of(
                    "north", Boolean.toString(connectsFence(state, stateAt(position, Direction.NORTH, blockAt), Direction.NORTH, fullBlock)),
                    "east", Boolean.toString(connectsFence(state, stateAt(position, Direction.EAST, blockAt), Direction.EAST, fullBlock)),
                    "south", Boolean.toString(connectsFence(state, stateAt(position, Direction.SOUTH, blockAt), Direction.SOUTH, fullBlock)),
                    "west", Boolean.toString(connectsFence(state, stateAt(position, Direction.WEST, blockAt), Direction.WEST, fullBlock))));
        }
        if (isCampfire(state)) {
            final BlockState below = blockAt.apply(new BlockPosition(position.x(), position.y() - 1, position.z()));
            final String value = Boolean.toString(below != null && "minecraft:hay_block".equals(below.namespacedIdentifier()));
            return state.hasProperty("signal_fire", value) ? state : state.withProperty("signal_fire", value);
        }
        if (isGrassBlock(state)) {
            final BlockState above = blockAt.apply(new BlockPosition(position.x(), position.y() + 1, position.z()));
            final boolean snowy = above != null && switch (above.identifier()) {
                case "snow", "snow_block", "powder_snow" -> true;
                default -> false;
            };
            final String value = Boolean.toString(snowy);
            return state.hasProperty("snowy", value) ? state : state.withProperty("snowy", value);
        }
        final BlockState body = plantBody(state);
        if (body != null) {
            // Only the growing end keeps the mapped head and its age. Weeping vines grow downward.
            final int step = body == WEEPING_VINES_PLANT ? -1 : 1;
            final BlockState next = blockAt.apply(new BlockPosition(position.x(), position.y() + step, position.z()));
            return plantBody(next) == body ? body : state;
        }
        if (!isStairs(state)) {
            return state;
        }
        final String facingName = state.properties().get("facing");
        final Direction facing = Direction.from(facingName);
        if (facing == null) {
            return state;
        }
        final String half = state.properties().get("half");
        final BlockState front = stateAt(position, facing, blockAt);
        final Direction frontFacing = stairFacing(front, half);
        if (frontFacing != null && frontFacing.axis() != facing.axis()
                && isDifferentStairs(stateAt(position, frontFacing.opposite(), blockAt), facing, half)) {
            return state.withProperty("shape", frontFacing == facing.left() ? "outer_left" : "outer_right");
        }
        final BlockState back = stateAt(position, facing.opposite(), blockAt);
        final Direction backFacing = stairFacing(back, half);
        if (backFacing != null && backFacing.axis() != facing.axis()
                && isDifferentStairs(stateAt(position, backFacing, blockAt), facing, half)) {
            return state.withProperty("shape", backFacing == facing.left() ? "inner_left" : "inner_right");
        }
        return state.withProperty("shape", "straight");
    }

    public static boolean isFence(final BlockState state) {
        return state != null && state.identifier().endsWith("_fence");
    }

    private static boolean isCampfire(final BlockState state) {
        return state != null && "minecraft".equals(state.namespace()) && switch (state.identifier()) {
            case "campfire", "soul_campfire" -> true;
            default -> false;
        };
    }

    private static boolean isGrassBlock(final BlockState state) {
        return state != null && "grass_block".equals(state.identifier());
    }

    private static BlockState plantBody(final BlockState state) {
        if (state == null) {
            return null;
        }
        return switch (state.identifier()) {
            case "kelp", "kelp_plant" -> KELP_PLANT;
            case "twisting_vines", "twisting_vines_plant" -> TWISTING_VINES_PLANT;
            case "weeping_vines", "weeping_vines_plant" -> WEEPING_VINES_PLANT;
            default -> null;
        };
    }

    public static boolean isStairs(final BlockState state) {
        return state != null && state.identifier().endsWith("_stairs");
    }

    private static boolean connectsFence(final BlockState fence, final BlockState adjacent,
            final Direction direction, final Predicate<BlockState> fullBlock) {
        if (adjacent == null || "air".equals(adjacent.identifier())) {
            return false;
        }
        if (isFence(adjacent)) {
            return fence.identifier().equals("nether_brick_fence") == adjacent.identifier().equals("nether_brick_fence");
        }
        if (adjacent.identifier().endsWith("_fence_gate")) {
            final Direction gateFacing = Direction.from(adjacent.properties().get("facing"));
            return gateFacing != null && gateFacing.axis() != direction.axis();
        }
        if (isStairs(adjacent)) {
            return Direction.from(adjacent.properties().get("facing")) == direction.opposite();
        }
        if (adjacent.identifier().endsWith("_slab")) {
            return "double".equals(adjacent.properties().get("type"));
        }
        if ("snow".equals(adjacent.identifier())) {
            return "8".equals(adjacent.properties().get("layers"));
        }
        return fullBlock.test(adjacent);
    }

    private static Direction stairFacing(final BlockState state, final String half) {
        return isStairs(state) && half != null && half.equals(state.properties().get("half"))
                ? Direction.from(state.properties().get("facing")) : null;
    }

    private static boolean isDifferentStairs(final BlockState state, final Direction facing, final String half) {
        return stairFacing(state, half) != facing;
    }

    private static BlockState stateAt(final BlockPosition position, final Direction direction,
            final Function<BlockPosition, BlockState> blockAt) {
        return blockAt.apply(new BlockPosition(position.x() + direction.dx, position.y(), position.z() + direction.dz));
    }

    private enum Direction {
        NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

        private final int dx;
        private final int dz;

        Direction(final int dx, final int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        static Direction from(final String name) {
            if (name == null) {
                return null;
            }
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (final IllegalArgumentException ignored) {
                return null;
            }
        }

        Direction opposite() {
            return values()[(this.ordinal() + 2) & 3];
        }

        Direction left() {
            return values()[(this.ordinal() + 3) & 3];
        }

        int axis() {
            return this.dx == 0 ? 0 : 1;
        }
    }

}
