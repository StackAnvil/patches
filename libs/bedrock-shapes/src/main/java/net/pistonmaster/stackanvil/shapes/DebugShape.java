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
package net.pistonmaster.stackanvil.shapes;

public record DebugShape(long networkId, Kind type, Point location,
                             Float scale, Point rotation, Float timeLeft, Float maxRenderDistance, Integer color,
                             Integer dimension, Long attachedEntity, Data data) {

    /** The dimension id that scripts send when they add a shape without a dimension. */
    public static final int ANY_DIMENSION = 3;

    public enum Kind { Line, Box, Sphere, Circle, Text, Arrow, Cylinder, Pyramid, Ellipsoid, Cone }

    public record Point(float x, float y, float z) {}

    public static long expiry(final Float seconds, final long now) {
        return seconds != null && seconds > 0F ? now + (long) (seconds * 1_000_000_000L) : Long.MAX_VALUE;
    }

    public DebugShape merge(final DebugShape previous) {
        if (previous == null || this.removal() || this.type != previous.type || this.networkId != previous.networkId) {
            return this;
        }
        return new DebugShape(this.networkId, this.type,
                this.location != null ? this.location : previous.location,
                this.scale != null ? this.scale : previous.scale,
                this.rotation != null ? this.rotation : previous.rotation,
                this.timeLeft,
                this.maxRenderDistance != null ? this.maxRenderDistance : previous.maxRenderDistance,
                this.color != null ? this.color : previous.color,
                this.dimension != null ? this.dimension : previous.dimension,
                this.attachedEntity != null ? this.attachedEntity : previous.attachedEntity,
                this.data != null ? this.data : previous.data);
    }

    public boolean removal() {
        return this.type == null;
    }

    public boolean visibleIn(final int dimension) {
        return this.dimension == null || this.dimension == ANY_DIMENSION || this.dimension == dimension;
    }

    public Text text() {
        return this.data instanceof Text text ? text : null;
    }

    /** The shape specific payload. */
    public sealed interface Data permits Text, Arrow, Box, Line, Segments, Cylinder, Pyramid, Ellipsoid, Cone {
    }

    public record Text(String text, boolean useRotation, Integer backgroundColor, float lineGapHeight, boolean depthTest,
                       boolean showBackface, boolean showTextBackface) implements Data {
    }

    /** Head length, head radius and head segments are optional on the wire. */
    public record Arrow(Point end, Float headLength, Float headRadius, Short headSegments) implements Data {
    }

    public record Box(Point bound) implements Data {
    }

    public record Line(Point end) implements Data {
    }

    /** The segment count of a sphere or a circle. */
    public record Segments(int segments) implements Data {
    }

    public record Cylinder(float radiusX, float radiusZ, float height, int segments) implements Data {
    }

    /** A missing depth uses the width. */
    public record Pyramid(float width, Float depth, float height) implements Data {
    }

    public record Ellipsoid(Point radii, int segments) implements Data {
    }

    public record Cone(float radiusX, float radiusZ, float height, int segments) implements Data {
    }

}
