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

package net.pistonmaster.stackanvil.jsonui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Applies the native slider component's completed-layout thumb and image updates. */
public final class NativeUiSlider {
    private NativeUiSlider() {}

    public static NativeUiLayout.Box apply(final NativeUiLayout.Box box) {
        final var children = box.children().stream().map(NativeUiSlider::apply).toList();
        final var result = withChildren(box, children);
        if (!box.node().type().equals("slider")) return result;
        final float value = fraction(box.node());
        return placeSteps(withChildren(result, result.children().stream()
                .map(child -> update(child, result, result, value)).toList()));
    }

    /**
     * Native slider_step_factory adds a control for each interior step 1..steps-2 at
     * (i * width / (steps - 1) - width / 2, 0), using the progress variant past the value. The program expands each
     * variant once at the slider center; hover selection happens with the other slider states.
     */
    private static NativeUiLayout.Box placeSteps(final NativeUiLayout.Box slider) {
        final Map<String, NativeUiLayout.Box> templates = new HashMap<>();
        final List<NativeUiLayout.Box> children = new ArrayList<>();
        for (final var child : slider.children()) {
            final String variant = child.node().string("slider_step_variant", "");
            if (variant.isEmpty()) children.add(child);
            else templates.putIfAbsent(variant, child);
        }
        if (templates.isEmpty()) return slider;
        final int count = steps(slider.node());
        final int value = (int) slider.node().number("slider_value", 0);
        final float width = slider.bounds().width();
        for (int step = 1; step < count - 1; step++) {
            final String kind = step > value ? "slider_step_progress" : "slider_step";
            final float offset = step * width / (count - 1) - width * .5F;
            for (final String variant : List.of(kind, kind + "_hover")) {
                final var template = templates.get(variant);
                if (template != null) children.add(translate(template, offset, 0, slider.clip()));
            }
        }
        return withChildren(slider, children);
    }

    /** Continuous values are normalized; stepped values are native option ordinals. */
    public static float fraction(final UiScene.Node node) {
        final int count = steps(node);
        final float value = node.number("slider_value", 0);
        return count >= 2 ? value / (count - 1) : value;
    }

    public static float pointerFraction(final NativeUiLayout.Box owner, final double x, final double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Non-finite slider pointer");
        final boolean vertical = vertical(owner.node());
        final var bounds = owner.bounds();
        final float start = vertical ? bounds.y() : bounds.x();
        final float extent = vertical ? bounds.height() : bounds.width();
        final float coordinate = (float) (vertical ? y : x);
        float value = extent > 0 ? (Math.clamp(coordinate, start, start + extent) - start) / extent : 0;
        if (owner.node().flag("slider_inverted", false)) value = 1 - value;
        final int count = steps(owner.node());
        return count >= 2 ? (float) stepIndex(value, count) / (count - 1) : value;
    }

    public static int stepIndex(final float fraction, final int count) {
        if (!Float.isFinite(fraction) || count < 1) throw new IllegalArgumentException("Invalid stepped slider input");
        if (count == 1) return 0;
        // The native multiply and half-step addition both round as float before floor.
        return (int) Math.floor(Math.clamp(fraction, 0, 1) * (count - 1) + .5F);
    }

    private static int steps(final UiScene.Node node) {
        return (int) node.number("slider_steps", 0);
    }

    private static boolean vertical(final UiScene.Node node) {
        return node.string("slider_direction", "horizontal").equals("vertical");
    }

    private static NativeUiLayout.Box update(final NativeUiLayout.Box box, final NativeUiLayout.Box parent,
                                                final NativeUiLayout.Box owner, final float fraction) {
        if (box.node().type().equals("slider")) return box;
        var result = box;
        if (named(box, owner, "slider_box_control")) {
            final float[] from = anchor(box.node().string("anchor_from", "center"));
            final float[] to = anchor(box.node().string("anchor_to", "center"));
            final boolean vertical = vertical(owner.node());
            final float value = owner.node().flag("slider_inverted", false) ? 1 - fraction : fraction;
            final var bounds = box.bounds();
            final var container = parent.bounds();
            // Native replaces both offset axes; the selected axis retains a parent-relative term.
            final float x = container.x() + container.width() * from[0] - bounds.width() * to[0]
                    + (vertical ? 0 : value * container.width() - owner.bounds().width() * .5F);
            final float y = container.y() + container.height() * from[1] - bounds.height() * to[1]
                    + (vertical ? value * container.height() - owner.bounds().height() * .5F : 0);
            result = translate(box, x - bounds.x(), y - bounds.y(), parent.clip());
        }
        if (box.node().type().equals("image")
                && (named(box, owner, "progress_control") || named(box, owner, "progress_hover_control"))) {
            // Runtime image state belongs to the same node used by animation and input caches.
            result.node().set("clip_ratio", 1 - fraction);
        }
        final var updated = result;
        return withChildren(updated, updated.children().stream()
                .map(child -> update(child, updated, owner, fraction)).toList());
    }

    private static boolean named(final NativeUiLayout.Box box, final NativeUiLayout.Box owner,
                                 final String property) {
        final String name = owner.node().string(property, "");
        return !name.isEmpty() && box.node().name().equals(name);
    }

    private static NativeUiLayout.Box translate(final NativeUiLayout.Box box, final float x, final float y,
                                                   final NativeUiLayout.Rect parentClip) {
        final var bounds = shifted(box.bounds(), x, y);
        final var clip = box.node().scroll() || box.node().flag("clips_children", false)
                ? parentClip.intersect(bounds) : parentClip;
        return new NativeUiLayout.Box(box.node(), bounds, clip, box.content(), shifted(box.scrollViewport(), x, y),
                box.layer(), box.children().stream().map(child -> translate(child, x, y, clip)).toList());
    }

    private static NativeUiLayout.Rect shifted(final NativeUiLayout.Rect bounds, final float x, final float y) {
        return new NativeUiLayout.Rect(bounds.x() + x, bounds.y() + y, bounds.width(), bounds.height());
    }

    private static NativeUiLayout.Box withChildren(final NativeUiLayout.Box box,
                                                     final List<NativeUiLayout.Box> children) {
        return new NativeUiLayout.Box(box.node(), box.bounds(), box.clip(), box.content(), box.scrollViewport(),
                box.layer(), children);
    }

    private static float[] anchor(final String name) {
        return switch (name) {
            case "top_left" -> new float[] {0, 0};
            case "top_middle" -> new float[] {.5F, 0};
            case "top_right" -> new float[] {1, 0};
            case "left_middle" -> new float[] {0, .5F};
            case "center" -> new float[] {.5F, .5F};
            case "right_middle" -> new float[] {1, .5F};
            case "bottom_left" -> new float[] {0, 1};
            case "bottom_middle" -> new float[] {.5F, 1};
            case "bottom_right" -> new float[] {1, 1};
            default -> throw new IllegalArgumentException("Unsupported native UI anchor");
        };
    }
}
