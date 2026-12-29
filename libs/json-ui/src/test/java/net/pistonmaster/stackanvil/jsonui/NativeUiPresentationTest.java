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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiPresentationTest {
    @Test
    void preservesAuthoredOrderForEqualCumulativeLayersAcrossNestedSubtrees() {
        final var background = node("background", "image", true);
        background.properties().addProperty("layer", 2);
        final var icon = node("icon", "image", true);
        icon.properties().addProperty("layer", -1);
        final var content = node("content", "panel", true, icon);
        content.properties().addProperty("layer", 3);
        final var sizer = node("sizer", "panel", true, content);
        for (final boolean reversed : new boolean[]{false, true}) {
            final var root = node("root", "panel", true, reversed ? sizer : background, reversed ? background : sizer);
            root.properties().addProperty("layer", 2);
            final var box = layout(root);
            assertSame(root.children().getFirst(), box.children().getFirst().node());
            final var images = NativeUiPresentation.draws(box, _ -> false).stream()
                    .filter(draw -> draw.box().node().type().equals("image")).toList();
            assertEquals(4, images.getFirst().box().layer());
            assertEquals(4, images.getLast().box().layer());
            assertEquals(reversed ? List.of(icon, background) : List.of(background, icon),
                    images.stream().map(draw -> draw.box().node()).toList());
        }
        icon.properties().addProperty("layer", -2);
        final var root = node("root", "panel", true, background, sizer);
        assertEquals(List.of(icon, background), NativeUiPresentation.draws(layout(root), _ -> false).stream()
                .map(draw -> draw.box().node()).filter(child -> child.type().equals("image")).toList());
    }

    /** Bedrock binds an edit box's text and placeholder controls by name anywhere below it, as authored packs nest them. */
    @Test
    void editBoxReplacesOnlyItsOwnNestedTextAndPlaceholderLabels() {
        final var text = node("display_text", "label", true);
        final var placeholder = node("place_holder_control", "label", true);
        final var clipper = node("clipper_panel", "panel", true, text, node("visibility_panel", "panel", true, placeholder));
        final var background = node("default", "image", true);
        final var hover = node("hover", "image", true);
        final var editBox = node("search", "edit_box", true, node("centering_panel", "panel", true, clipper), background, hover);
        editBox.properties().addProperty("input", 0);
        editBox.properties().addProperty("text_control", "display_text");
        editBox.properties().addProperty("place_holder_control", "place_holder_control");
        editBox.properties().addProperty("default_control", "default");
        editBox.properties().addProperty("hover_control", "hover");
        final var unrelated = node("place_holder_control", "label", true);
        unrelated.properties().addProperty("text", "unrelated");
        final var nodes = NativeUiPresentation.draws(layout(node("root", "panel", true, editBox, node("caption", "panel", true, unrelated))),
                _ -> false).stream().map(draw -> draw.box().node()).toList();
        // Equal records are distinct controls here, so compare identities.
        assertTrue(nodes.stream().noneMatch(node -> node == text || node == placeholder || node == hover));
        assertTrue(nodes.stream().anyMatch(node -> node == background));
        assertTrue(nodes.stream().anyMatch(node -> node == unrelated));
    }

    @Test
    void nativeToggleGroupsSelectCheckedHoverAndLockedStatesWithoutFormAnnotations() {
        final var states = List.of("checked", "unchecked", "checked_hover", "unchecked_hover",
                "checked_locked", "unchecked_locked", "checked_locked_hover", "unchecked_locked_hover");
        final var children = states.stream().map(name -> node(name, "panel", true)).toList();
        final var toggle = node("group", "toggle", true, children.toArray(UiScene.Node[]::new));
        children.forEach(child -> toggle.properties().addProperty(child.name() + "_control", child.name()));
        for (final boolean checked : new boolean[]{false, true}) {
            toggle.properties().addProperty("toggle_state", checked);
            for (final boolean enabled : new boolean[]{false, true}) {
                toggle.properties().addProperty("enabled", enabled);
                for (final boolean pointed : new boolean[]{false, true}) {
                    final String name = (checked ? "checked" : "unchecked") + (enabled ? "" : "_locked") + (pointed ? "_hover" : "");
                    final var selected = children.stream().filter(child -> child.name().equals(name)).findFirst().orElseThrow();
                    assertEquals(List.of(toggle, selected), NativeUiPresentation.draws(layout(toggle), _ -> pointed)
                            .stream().map(draw -> draw.box().node()).toList());
                }
            }
        }
    }

    @Test
    void recipeCommandsSelectHoverAndLockedBranchesWithoutAnUnrelatedCloseAnnotation() {
        final var normal = node("normal", "panel", true);
        final var hover = node("hover", "panel", true);
        final var locked = node("locked", "panel", true);
        final var recipe = node("recipe", "button", true, normal, hover, locked);
        recipe.properties().add("recipe_actions", new JsonArray());
        recipe.properties().addProperty("default_control", normal.name());
        recipe.properties().addProperty("hover_control", hover.name());
        recipe.properties().addProperty("locked_control", locked.name());
        for (final boolean enabled : new boolean[]{true, false}) {
            recipe.properties().addProperty("enabled", enabled);
            for (final boolean pointed : new boolean[]{false, true}) {
                final var draws = NativeUiPresentation.draws(layout(recipe), _ -> pointed);
                final var selected = !enabled ? locked : pointed ? hover : normal;
                assertEquals(List.of(recipe, selected), draws.stream().map(draw -> draw.box().node()).toList());
            }
        }
    }

    @Test
    void showsScrollControlsOnlyForOverflowOrAnExplicitAlwaysVisibleOwner() {
        for (final boolean grouped : new boolean[] {false, true}) {
            final var content = node("content", "panel", true);
            final var track = node("track", "scroll_track", true);
            final var thumb = node("thumb", "scrollbar_box", true);
            final var controls = node("controls", "panel", true, track, thumb);
            final var scroll = grouped ? node("scroll", "scroll_view", true, content, controls)
                : node("scroll", "scroll_view", true, content, track, thumb);
            scroll.properties().addProperty("scroll_content", "content");
            scroll.properties().addProperty("scrollbar_track", "track");
            scroll.properties().addProperty("scrollbar_box", "thumb");
            if (grouped) scroll.properties().addProperty("scroll_box_and_track_panel", "controls");
            final var otherOwner = node("controls", "image", true);
            final var root = node("root", "panel", true, scroll, otherOwner);
            for (final boolean alwaysVisible : new boolean[] {false, true, false}) {
                scroll.properties().addProperty("scrollbar_always_visible", alwaysVisible);
                for (final int height : new int[] {11, 12, 13, 12}) {
                    content.properties().getAsJsonArray("size").set(1, new JsonPrimitive(height));
                    final var draws = NativeUiPresentation.draws(layout(root), _ -> false);
                    final boolean shown = alwaysVisible || height > 12;
                    assertEquals(shown, draws.stream().anyMatch(draw -> draw.box().node() == track));
                    assertEquals(shown, draws.stream().anyMatch(draw -> draw.box().node() == thumb));
                    assertTrue(draws.stream().anyMatch(draw -> draw.box().node() == otherOwner));
                    assertTrue(track.flag("visible", false));
                    assertTrue(thumb.flag("visible", false));
                    assertTrue(content.flag("visible", false));
                }
            }
        }
    }

    @Test
    void keepsLocalImageOpacitySeparateFromExplicitAncestorPropagation() {
        final var child = node("content", "button", true);
        child.properties().addProperty("alpha", .6F);
        final var transparent = node("background", "image", true, child);
        transparent.properties().addProperty("alpha", 0);
        final var ancestor = node("ancestor", "panel", true, transparent);
        ancestor.properties().addProperty("alpha", .5F);
        ancestor.properties().addProperty("propagate_alpha", true);
        for (final boolean propagate : new boolean[] {false, true, false}) {
            transparent.properties().addProperty("propagate_alpha", propagate);
            final var draws = NativeUiPresentation.draws(layout(ancestor), _ -> false);
            final var content = draws.stream().filter(draw -> draw.box().node() == child).findFirst();
            if (propagate) assertTrue(content.isEmpty());
            else assertEquals(.3F, content.orElseThrow().alpha(), .001F);
            assertTrue(draws.stream().noneMatch(draw -> draw.box().node() == transparent));
        }
    }

    @Test
    void onlyTheSelectedToggleVisualContributesToItsChildSizedRow() {
        final var off = node("off", "image", true);
        final var on = node("on", "image", true);
        final var over = node("over", "image", true);
        final var toggle = node("toggle", "toggle", true, off, on, over);
        toggle.properties().getAsJsonArray("size").set(1, new JsonPrimitive("100%c"));
        toggle.properties().addProperty("unchecked_control", "off");
        toggle.properties().addProperty("checked_control", "on");
        toggle.properties().addProperty("checked_hover_control", "over");
        for (final var child : toggle.children()) child.properties().addProperty("visible_when_active", true);
        for (final boolean checked : new boolean[]{false, true, false, true}) {
            toggle.properties().addProperty("toggle_state", checked);
            NativeUiPresentation.updateStateControls(toggle, _ -> checked, _ -> false);
            final var box = layout(toggle);
            assertEquals(12, box.bounds().height());
            assertEquals(1, box.children().stream().filter(child -> child.bounds().height() > 0).count());
            assertSame(checked ? over : off, box.children().stream()
                .filter(child -> child.bounds().height() > 0).findFirst().orElseThrow().node());
        }
    }

    @Test
    void restoresOnlyTheSelectedSliderSubtreeBeforeMeasuringAndKeepsItsIdentities() {
        final var normal = state("normal", true);
        final var hover = state("over", false);
        final var unrelated = node("unrelated", "panel", false);
        final var slider = node("range", "slider", true, normal, hover, unrelated);
        slider.properties().addProperty("input", 17);
        slider.properties().addProperty("default_control", "normal");
        slider.properties().addProperty("hover_control", "over");
        for (final boolean hovered : new boolean[] {false, true, false, true}) {
            NativeUiPresentation.updateStateControls(slider, _ -> hovered, _ -> false);
            assertFalse(NativeUiPresentation.updateStateControls(slider, _ -> hovered, _ -> false));
            final var box = layout(slider);
            final var active = box.children().get(hovered ? 1 : 0);
            final var inactive = box.children().get(hovered ? 0 : 1);
            assertSame(hovered ? hover : normal, active.node());
            assertEquals(30, active.bounds().width());
            assertEquals(30, active.children().getFirst().bounds().width());
            assertEquals(0, inactive.bounds().width());
            assertEquals(0, inactive.children().getFirst().bounds().width());
            assertEquals(0, active.children().get(1).bounds().width());
            assertEquals(0, active.children().get(1).children().getFirst().bounds().width());
            assertEquals(0, box.children().get(2).bounds().width());
            final var draws = NativeUiPresentation.draws(box, _ -> hovered);
            assertTrue(draws.stream().anyMatch(draw -> draw.box().node() == active.children().getFirst().node()));
            assertFalse(draws.stream().anyMatch(draw -> draw.box().node() == inactive.node()));
            assertFalse(unrelated.flag("visible", true));
            assertEquals(17, slider.properties().get("input").getAsInt());
        }
        hover.children().get(1).properties().addProperty("visible_when_active", true);
        assertTrue(NativeUiPresentation.updateStateControls(slider, _ -> true, _ -> false));
        assertEquals(30, layout(slider).children().get(1).children().get(1).bounds().width());
        assertEquals(30, layout(slider).children().get(1).children().get(1).children().getFirst().bounds().width());
    }

    @Test
    void appliesLockedThenIndentThenHoverThenDefaultThumbPriority() {
        for (final boolean enabled : new boolean[] {false, true}) {
            for (final boolean hovered : new boolean[] {false, true}) {
                for (final boolean selected : new boolean[] {false, true}) {
                    final var thumb = thumb();
                    thumb.properties().addProperty("enabled", enabled);
                    NativeUiPresentation.updateStateControls(thumb, _ -> hovered, _ -> selected);
                    final int activeIndex = !enabled ? 2 : selected ? 3 : hovered ? 1 : 0;
                    final var box = layout(thumb);
                    for (int index = 0; index < box.children().size(); index++) {
                        assertEquals(index == activeIndex ? 30 : 0, box.children().get(index).bounds().width());
                    }
                    final var draws = NativeUiPresentation.draws(box, _ -> hovered);
                    assertTrue(draws.stream().anyMatch(draw -> draw.box().node() == box.children().get(activeIndex).node()));
                    assertTrue(draws.stream().allMatch(draw -> draw.enabled() == enabled));
                    assertEquals(23, thumb.properties().get("input").getAsInt());
                }
            }
        }
    }

    @Test
    void inheritsDisabledOwnersAndResetsHiddenOwnersWithoutLosingTheirState() {
        final var thumb = thumb();
        final var owner = node("owner", "panel", true, thumb);
        owner.properties().addProperty("enabled", false);
        NativeUiPresentation.updateStateControls(owner, _ -> true, _ -> true);
        assertEquals(30, layout(owner).children().getFirst().children().get(2).bounds().width());
        owner.properties().addProperty("visible", false);
        assertTrue(NativeUiPresentation.updateStateControls(owner, _ -> true, _ -> true));
        assertTrue(thumb.children().stream().noneMatch(child -> child.flag("visible", true)));
        assertTrue(NativeUiPresentation.draws(layout(owner), _ -> true).isEmpty());
        owner.properties().addProperty("visible", true);
        owner.properties().addProperty("enabled", true);
        assertTrue(NativeUiPresentation.updateStateControls(owner, _ -> true, _ -> true));
        final var box = layout(owner).children().getFirst();
        assertSame(thumb, box.node());
        assertEquals(30, box.children().get(3).bounds().width());
        assertEquals(0, box.children().get(2).bounds().width());
    }

    @Test
    void leavesOtherControlVisibilityAndResponseOwnershipUntouched() {
        final var hidden = state("hidden", false);
        final var button = node("button", "button", true, hidden);
        button.properties().addProperty("hover_control", "hidden");
        final var response = new UiScene.Node(button.name(), button.type(), button.properties(), button.children(), 7);
        assertFalse(NativeUiPresentation.updateStateControls(response, _ -> true, _ -> true));
        assertFalse(hidden.flag("visible", true));
        assertEquals(0, layout(response).children().getFirst().bounds().width());
        assertEquals(7, response.action());
        assertEquals(1, response.children().size());
    }

    private static UiScene.Node thumb() {
        final var thumb = node("thumb", "slider_box", true,
            state("normal", true), state("over", false), state("locked", false), state("indent", false));
        thumb.properties().addProperty("input", 23);
        thumb.properties().addProperty("default_control", "normal");
        thumb.properties().addProperty("hover_control", "over");
        thumb.properties().addProperty("locked_control", "locked");
        thumb.properties().addProperty("indent_control", "indent");
        return thumb;
    }

    private static UiScene.Node state(final String name, final boolean visible) {
        final var image = node(name + "_image", "image", visible);
        image.properties().addProperty("visible_when_active", true);
        final var nestedImage = node(name + "_nested_image", "image", false);
        nestedImage.properties().addProperty("visible_when_active", true);
        final var conditional = node(name + "_conditional", "panel", false, nestedImage);
        conditional.properties().addProperty("visible_when_active", false);
        final var state = node(name, "panel", visible, image, conditional);
        state.properties().addProperty("visible_when_active", visible);
        return state;
    }

    private static UiScene.Node node(final String name, final String type, final boolean visible,
                                              final UiScene.Node... children) {
        final JsonObject properties = new JsonObject();
        properties.addProperty("visible", visible);
        final JsonArray size = new JsonArray();
        size.add(30);
        size.add(12);
        properties.add("size", size);
        return new UiScene.Node(name, type, properties, List.of(children), Integer.MIN_VALUE);
    }

    private static NativeUiLayout.Box layout(final UiScene.Node root) {
        return new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(root, 300, 200, Map.of());
    }
}
