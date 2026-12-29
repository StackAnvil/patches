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

import java.util.ArrayList;
import java.util.List;

/** Runtime interpolation from CubeConverter particle definitions, with host-supplied expression inputs. */
public final class ParticleCurves {
    private ParticleCurves() {}

    @FunctionalInterface
    public interface Input<C> {
        float evaluate(C context);
    }

    public static <C> Curve<C> simple(String type, Input<C> input, Input<C> range, List<Input<C>> nodes) {
        if (nodes.size() < 2 || switch (type) {
            case "linear" -> false;
            case "bezier" -> nodes.size() != 4;
            case "catmull_rom" -> nodes.size() < 4;
            default -> true;
        }) throw new IllegalArgumentException("Invalid particle curve");
        return new Simple<>(type, input, range, List.copyOf(nodes));
    }

    public static <C> Curve<C> chain(Input<C> input, List<Node> points, boolean legacy) {
        if (points.size() < 2) throw new IllegalArgumentException("A chain needs at least two nodes");
        final List<Segment> segments = new ArrayList<>();
        for (int index = 1; index < points.size(); index++) {
            final Node left = points.get(index - 1), right = points.get(index);
            segments.add(new Segment(left.time, right.time, left.right, right.left,
                    left.right + left.rightSlope / 3F, right.left - right.leftSlope / 3F));
        }
        return new Chain<>(input, List.copyOf(segments), legacy);
    }

    public interface Curve<C> {
        Float sample(C environment);
    }

    private record Simple<C>(String type, Input<C> input, Input<C> range,
                          List<Input<C>> nodes) implements Curve<C> {
        @Override
        public Float sample(final C environment) {
            final float input = this.input.evaluate(environment);
            final float time = input / Math.max(Math.ulp(1F), this.range.evaluate(environment));
            final int size = this.nodes.size();
            if (this.type.equals("bezier")) {
                // Evaluate all four expressions before clamping so their side effects are preserved.
                final float last = this.node(3, environment), right = this.node(2, environment);
                final float left = this.node(1, environment), first = this.node(0, environment);
                if (time <= 0) return first;
                if (time >= 1) return last;
                return bezier(time, first, left, right, last);
            }
            final boolean catmull = this.type.equals("catmull_rom");
            if (size == 0 || catmull && size < 4) return 0F;
            if (time <= 0 || size == 1) return this.node(catmull ? 1 : 0, environment);
            if (time >= 1) return this.node(catmull ? size - 2 : size - 1, environment);
            final float scaled = time * (size - (catmull ? 3 : 1));
            final int index = (int) Math.floor(scaled);
            final float fraction = scaled - index;
            if (!catmull) {
                final float right = this.node(index + 1, environment), left = this.node(index, environment);
                return fraction * (right - left) + left;
            }
            final float a = this.node(index, environment), b = this.node(index + 1, environment);
            final float c = this.node(index + 2, environment), d = this.node(index + 3, environment);
            return ((((b - c) * 3F + (d - a)) * fraction + ((c * 4F - 5F * b + a + a) - d))
                    * fraction + (c - a)) * fraction * .5F + b;
        }

        private float node(final int index, final C environment) {
            return this.nodes.get(index).evaluate(environment);
        }
    }

    public record Node(float time, float left, float right, float leftSlope, float rightSlope) {}
    private record Segment(float start, float end, float left, float right, float leftControl, float rightControl) {}

    private record Chain<C>(Input<C> input, List<Segment> segments, boolean legacy) implements Curve<C> {
        @Override
        public Float sample(final C environment) {
            // Without a segment there is no value to assign.
            if (this.segments.isEmpty()) return null;
            final float time = this.input.evaluate(environment);
            if (time <= this.segments.get(0).start) return this.segments.get(0).left;
            var last = this.segments.get(this.segments.size() - 1);
            // Old effects clamp to the final value at the end of the first segment.
            if (time >= (legacy ? this.segments.get(0) : last).end) return last.right;
            for (final Segment segment : this.segments) {
                if (segment.start <= time && time <= segment.end) {
                    final float duration = segment.end - segment.start;
                    if (duration < Math.ulp(1F)) return segment.left;
                    final float fraction = (time - segment.start) / duration;
                    if (fraction <= 0) return segment.left;
                    if (fraction >= 1) return segment.right;
                    return bezier(fraction, segment.left, segment.leftControl, segment.rightControl, segment.right);
                }
            }
            return 0F;
        }
    }

    private static float bezier(final float time, final float first, final float left, final float right, final float last) {
        final float inverse = 1F - time, square = time * time, inverseSquare = inverse * inverse;
        final float leftTerm = time * 3F * inverseSquare * left;
        final float rightTerm = square * 3F * inverse * right;
        final float firstTerm = inverse * inverseSquare * first;
        return time * square * last + (rightTerm + (leftTerm + firstTerm));
    }
}
