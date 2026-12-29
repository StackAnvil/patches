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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** Selects native visual states before layout while preserving control identities. */
public final class NativeUiPresentation {
    private static final List<String> SLIDER_STATES = List.of("default_control", "hover_control");
    private static final List<String> TOGGLE_STATES = List.of("checked_control", "unchecked_control",
        "checked_hover_control", "unchecked_hover_control", "checked_locked_control", "unchecked_locked_control",
        "checked_locked_hover_control", "unchecked_locked_hover_control");
    private static final List<String> THUMB_STATES = List.of("default_control", "hover_control", "locked_control", "indent_control");

    private NativeUiPresentation() {}

    public static boolean updateStateControls(final UiScene.Node root,
                                      final Predicate<UiScene.Node> hovered,
                                      final Predicate<UiScene.Node> selected) {
        return updateStateControls(root, true, true, false, null, hovered, selected);
    }

    private static boolean updateStateControls(final UiScene.Node node, final boolean inheritedVisible,
                                               final boolean inheritedEnabled, final boolean stateBranch,
                                               final Boolean activeState, final Predicate<UiScene.Node> hovered,
                                               final Predicate<UiScene.Node> selected) {
        // Native named-state setters replace the branch root's authored visibility, not its descendants' bindings.
        final boolean ownVisible = activeState != null ? activeState
            : stateBranch ? node.flag("visible_when_active", node.flag("visible", true)) : node.flag("visible", true);
        final boolean visible = inheritedVisible && ownVisible && !node.flag("ignored", false);
        boolean changed = false;
        if (stateBranch && node.flag("visible", true) != visible) {
            node.set("visible", visible);
            changed = true;
        }
        final boolean enabled = inheritedEnabled && node.flag("enabled", true);
        final List<String> states = switch (node.type()) {
            case "slider" -> SLIDER_STATES;
            case "slider_box" -> THUMB_STATES;
            case "toggle" -> TOGGLE_STATES;
            default -> List.of();
        };
        final String selectedName;
        if (states.isEmpty()) {
            selectedName = "";
        } else {
            final String selectedProperty = node.type().equals("toggle")
                ? (node.flag("toggle_state", false) ? "checked" : "unchecked")
                    + (!enabled ? "_locked" : "") + (hovered.test(node) ? "_hover" : "") + "_control"
                : node.type().equals("slider_box")
                ? !enabled ? "locked_control" : selected.test(node) ? "indent_control" : hovered.test(node) ? "hover_control" : "default_control"
                : hovered.test(node) ? "hover_control" : "default_control";
            final String requestedName = node.string(selectedProperty, "");
            selectedName = !requestedName.isEmpty() || !node.type().equals("toggle") ? requestedName
                : node.string((node.flag("toggle_state", false) ? "checked" : "unchecked") + "_control", "");
        }
        for (final var child : node.children()) {
            Boolean active = null;
            for (final String state : states) {
                final String name = node.string(state, "");
                if (!name.isEmpty() && name.equals(child.name())) {
                    active = name.equals(selectedName);
                    break;
                }
            }
            changed |= updateStateControls(child, visible, enabled, stateBranch || active != null, active, hovered, selected);
        }
        return changed;
    }

    public static List<Draw> draws(final NativeUiLayout.Box root, final Predicate<NativeUiLayout.Box> hovered) {
        return draws(root, hovered, node -> new Opacity(node.number("alpha", 1), node.number("alpha", 1)));
    }

    public static List<Draw> draws(final NativeUiLayout.Box root, final Predicate<NativeUiLayout.Box> hovered,
                           final Function<UiScene.Node, Opacity> opacity) {
        return draws(root, hovered, opacity, _ -> false);
    }

    public static List<Draw> draws(final NativeUiLayout.Box root, final Predicate<NativeUiLayout.Box> hovered,
                           final Function<UiScene.Node, Opacity> opacity,
                           final Predicate<UiScene.Node> retainedButtons) {
        return draws(root, hovered, opacity, retainedButtons, _ -> false);
    }

    /**
     * Retained Button components apply their named setters before layout. A control marked
     * {@code selected_cell_visible} draws only while {@code selectedCell} accepts it.
     */
    public static List<Draw> draws(final NativeUiLayout.Box root, final Predicate<NativeUiLayout.Box> hovered,
                           final Function<UiScene.Node, Opacity> opacity,
                           final Predicate<UiScene.Node> retainedButtons,
                           final Predicate<UiScene.Node> selectedCell) {
        final List<Draw> result = new ArrayList<>();
        collect(root, new Opacity(1, 1), true, hovered, opacity, retainedButtons, selectedCell,
            Collections.newSetFromMap(new IdentityHashMap<>()), result);
        // Native traversal retains authored child order. Sort the complete draw list
        // so equal cumulative layers keep that order across different subtrees.
        return byLayer(result);
    }

    /** A stable sort by layer. A scene has few distinct layers, so each draw goes to its layer's bucket. */
    private static List<Draw> byLayer(final List<Draw> draws) {
        final int size = draws.size();
        final float[] layers = new float[size];
        boolean sorted = true;
        for (int index = 0; index < size; index++) {
            layers[index] = draws.get(index).box().layer();
            if (index > 0 && Float.compare(layers[index - 1], layers[index]) > 0) sorted = false;
        }
        if (sorted) return draws;
        final float[] keys = layers.clone();
        Arrays.sort(keys);
        int unique = 0;
        for (final float key : keys) if (unique == 0 || Float.compare(keys[unique - 1], key) != 0) keys[unique++] = key;
        final int[] bucket = new int[size];
        final int[] next = new int[unique + 1];
        for (int index = 0; index < size; index++) next[(bucket[index] = Arrays.binarySearch(keys, 0, unique, layers[index])) + 1]++;
        for (int key = 0; key < unique; key++) next[key + 1] += next[key];
        final Draw[] ordered = new Draw[size];
        for (int index = 0; index < size; index++) ordered[next[bucket[index]]++] = draws.get(index);
        return new ArrayList<>(Arrays.asList(ordered));
    }

    private static void collect(final NativeUiLayout.Box box, final Opacity inheritedAlpha,
                                final boolean inheritedEnabled, final Predicate<NativeUiLayout.Box> hovered,
                                final Function<UiScene.Node, Opacity> opacity,
                                final Predicate<UiScene.Node> retainedButtons,
                                final Predicate<UiScene.Node> selectedCell,
                                final Set<UiScene.Node> hidden, final List<Draw> result) {
        final var node = box.node();
        if (hidden.contains(node) || !node.flag("visible", true) || node.flag("ignored", false)
            || node.flag("selected_cell_visible", false) && !selectedCell.test(node)) return;
        if (node.scroll() && !node.flag("scrollbar_always_visible", false) && NativeUiScroll.maximum(box) == 0) {
            final var panel = NativeUiScroll.descendant(box, node.string("scroll_box_and_track_panel", ""));
            if (panel != null) hidden.add(panel.node());
            else {
                for (final String property : List.of("scrollbar_track", "scrollbar_box")) {
                    final var control = NativeUiScroll.descendant(box, node.string(property, ""));
                    if (control != null) hidden.add(control.node());
                }
            }
        }
        final Opacity local = opacity.apply(node);
        final Opacity alpha = new Opacity(inheritedAlpha.current * Math.clamp(local.current, 0, 1),
            inheritedAlpha.potential * Math.clamp(local.potential, 0, 1));
        final boolean enabled = inheritedEnabled && node.flag("enabled", true);
        if (alpha.potential > 0) result.add(new Draw(box, alpha.current, alpha.potential, enabled));
        // Native image opacity is local unless the owner explicitly enables propagation.
        // Dialogs use transparent image owners whose labels and buttons remain opaque.
        final Opacity childAlpha = node.flag("propagate_alpha", false) ? alpha : inheritedAlpha;
        if (childAlpha.potential == 0 || box.children().isEmpty()) return;
        final boolean isHovered = node.interactive() && hovered.test(box);
        final Set<String> excluded = new HashSet<>();
        if (!node.type().equals("slider") && !node.type().equals("slider_box") && !retainedButtons.test(node)) {
            select(node, excluded, !enabled ? "locked_control" : isHovered ? "hover_control" : "default_control", "default_control",
                "default_control", "hover_control", "pressed_control", "locked_control");
        }
        if (node.type().equals("toggle")) {
            final String state = node.flag("toggle_state", false) ? "checked" : "unchecked";
            select(node, excluded, state + (!enabled ? "_locked" : "") + (isHovered ? "_hover" : "") + "_control", state + "_control",
                "checked_control", "unchecked_control", "checked_hover_control", "unchecked_hover_control",
                "checked_locked_control", "unchecked_locked_control", "checked_locked_hover_control", "unchecked_locked_hover_control");
        }
        if (node.type().equals("slider")) {
            select(node, excluded, isHovered ? "background_hover_control" : "background_control", "background_control",
                "background_control", "background_hover_control");
            select(node, excluded, isHovered ? "progress_hover_control" : "progress_control", "progress_control",
                "progress_control", "progress_hover_control");
        }
        if (node.type().equals("edit_box") && node.has("input")) {
            // The Java editor draws the value and its hint in place of these authored labels.
            // Bedrock finds them by name anywhere below the edit box, often inside centering panels.
            for (final String property : List.of("text_control", "place_holder_control")) {
                final var control = editBoxControl(box, property);
                if (control != null) hidden.add(control.node());
            }
        }
        for (final var child : box.children()) {
            if (excluded.contains(child.node().name())) continue;
            final String step = child.node().string("slider_step_variant", "");
            if (!step.isEmpty() && step.endsWith("_hover") != isHovered) continue;
            collect(child, childAlpha, enabled, hovered, opacity, retainedButtons, selectedCell, hidden, result);
        }
    }

    /**
     * The hover text renderer that draws this frame, or null. Bedrock draws a hover text renderer only while its
     * control is shown, so a pack decides the tooltip through its visible state controls and its hover text binding.
     * When several are shown, the last in draw order is on top.
     */
    public static UiScene.Node hoverText(final List<Draw> draws) {
        UiScene.Node result = null;
        for (final Draw draw : draws) {
            final var node = draw.box().node();
            if (draw.enabled() && draw.alpha() > 0 && node.type().equals("custom")
                && node.string("renderer", "").equals("hover_text_renderer")
                && !node.string("hover_text", "").isEmpty()) result = node;
        }
        return result;
    }

    /** The first control below an edit box whose name equals the edit box's {@code property}, as Bedrock binds it. */
    public static NativeUiLayout.Box editBoxControl(final NativeUiLayout.Box editBox, final String property) {
        return NativeUiScroll.descendant(editBox, editBox.node().string(property, ""));
    }

    private static void select(final UiScene.Node node, final Set<String> excluded,
                               final String selectedProperty, final String fallbackProperty, final String... states) {
        String selected = node.string(selectedProperty, "");
        if (selected.isEmpty()) selected = node.string(fallbackProperty, "");
        for (final String state : states) {
            final String name = node.string(state, "");
            if (!name.isEmpty() && !name.equals(selected)) excluded.add(name);
        }
    }

    public record Opacity(float current, float potential) {}

    public record Draw(NativeUiLayout.Box box, float alpha, float potential, boolean enabled) {}
}
