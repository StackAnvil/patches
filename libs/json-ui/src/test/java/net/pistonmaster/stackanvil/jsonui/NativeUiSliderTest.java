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

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiSliderTest {
    @Test
    void positionsThumbAcrossTheFullOwnerExtentAndMovesItsChildren() {
        final var skin = box("skin", "image", "{}", 142, 42, 10, 16);
        final var thumb = box("thumb", "slider_box", "{\"offset\":[7,12]}", 142, 42, 10, 16, skin);
        final var owner = owner("{\"slider_value\":0,\"slider_box_control\":\"thumb\"}", thumb);
        final var placed = NativeUiSlider.apply(owner).children().getFirst();
        assertEquals(95, placed.bounds().x());
        assertEquals(42, placed.bounds().y());
        assertEquals(placed.bounds(), placed.children().getFirst().bounds());
        assertEquals(142, thumb.bounds().x());
        assertSame(thumb.node(), placed.node());
        assertEquals(owner.clip(), placed.clip());
    }

    @Test
    void preservesAnchorsWithNestedParentTermsAndClearsTheOtherOffsetAxis() {
        final var thumb = box("thumb", "slider_box", "{\"anchor_from\":\"bottom_right\",\"anchor_to\":\"top_left\"}", 0, 0, 10, 16);
        final var parent = box("wrapper", "panel", "{}", 120, 30, 40, 20, thumb);
        final var owner = owner("{\"slider_direction\":\"vertical\",\"slider_inverted\":true,\"slider_value\":0.25,\"slider_box_control\":\"thumb\"}", parent);
        final var placed = NativeUiSlider.apply(owner).children().getFirst().children().getFirst();
        assertEquals(160, placed.bounds().x());
        assertEquals(35, placed.bounds().y());
    }

    @Test
    void updatesBothNamedProgressImagesWithoutRewritingTexturesOrNestedSliders() {
        final var normal = box("normal", "image", "{\"clip_direction\":\"right\",\"texture\":\"tex\"}", 100, 20, 80, 60);
        final var hover = box("hover", "image", "{\"visible\":false}", 100, 20, 80, 60);
        final var unrelated = box("", "image", "{}", 100, 20, 80, 60);
        final var nested = owner("{\"slider_value\":0.75,\"progress_control\":\"normal\"}",
                box("normal", "image", "{}", 100, 20, 80, 60));
        final var owner = owner("{\"slider_steps\":5,\"slider_value\":1,\"progress_control\":\"normal\",\"progress_hover_control\":\"hover\"}", normal, hover, unrelated, nested);
        final var placed = NativeUiSlider.apply(owner);
        assertEquals(.75F, placed.children().get(0).node().number("clip_ratio", -1));
        assertEquals(.75F, placed.children().get(1).node().number("clip_ratio", -1));
        assertEquals(.25F, placed.children().get(3).children().getFirst().node().number("clip_ratio", -1));
        assertEquals("tex", placed.children().getFirst().node().string("texture", ""));
        assertEquals("right", placed.children().getFirst().node().string("clip_direction", ""));
        assertSame(normal.node(), placed.children().getFirst().node());
        assertSame(normal.node(), NativeUiSlider.apply(owner).children().getFirst().node());
        assertSame(unrelated.node(), placed.children().get(2).node());
    }

    @Test
    void placesInteriorStepMarksAndSwitchesToProgressMarksPastTheValue() {
        // Native draws CubeCraft's three-option sliders with one mark in the middle of the track.
        final var step = box("plain", "image", "{\"slider_step_variant\":\"slider_step\"}", 139, 47, 2, 6);
        final var stepHover = box("plain_hover", "image", "{\"slider_step_variant\":\"slider_step_hover\"}", 139, 47, 2, 6);
        final var progress = box("progress", "image", "{\"slider_step_variant\":\"slider_step_progress\"}", 139, 47, 2, 6);
        final var track = box("track", "image", "{}", 100, 20, 80, 60);
        final var placed = NativeUiSlider.apply(owner("{\"slider_steps\":5,\"slider_value\":1}", track, step, stepHover, progress))
                .children();
        assertEquals(List.of("track", "plain", "plain_hover", "progress", "progress"),
                placed.stream().map(child -> child.node().name()).toList());
        assertEquals(List.of(100F, 119F, 119F, 139F, 159F), placed.stream().map(child -> child.bounds().x()).toList());
        assertEquals(1, NativeUiSlider.apply(owner("{\"slider_steps\":2,\"slider_value\":0}", track, step)).children().size());
    }

    @Test
    void usesFloatHalfStepRoundingAndFullOwnerPointerBounds() {
        assertEquals(1, NativeUiSlider.stepIndex(Math.nextDown(.25F), 3));
        assertEquals(0, NativeUiSlider.stepIndex(1, 1));
        assertThrows(IllegalArgumentException.class, () -> NativeUiSlider.stepIndex(0, 0));
        final var owner = owner("{\"slider_steps\":5,\"slider_inverted\":true}");
        assertEquals(1, NativeUiSlider.pointerFraction(owner, 0, 0));
        assertEquals(0, NativeUiSlider.pointerFraction(owner, 200, 0));
        assertEquals(.75F, NativeUiSlider.pointerFraction(owner, 120, 0));
        assertEquals(.5F, NativeUiSlider.pointerFraction(owner, 140, 0));
        assertEquals(.25F, NativeUiSlider.fraction(owner("{\"slider_steps\":5,\"slider_value\":1}").node()));
        assertEquals(.25F, NativeUiSlider.fraction(owner("{\"slider_steps\":1,\"slider_value\":0.25}").node()));
        assertThrows(IllegalArgumentException.class, () -> NativeUiSlider.stepIndex(Float.NaN, 3));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_SLIDER_PLACEMENT", matches = ".+")
    void matchesOriginalNativePointerAndThumbControls() throws Exception {
        final var directory = Path.of(System.getenv("STACKANVIL_SLIDER_PLACEMENT"));
        final var pointers = JsonParser.parseString(Files.readString(directory.resolve("native-slider-pointer-probe-result.json"))).getAsJsonObject();
        for (final var entry : pointers.getAsJsonArray("rows")) {
            final var row = entry.getAsJsonObject();
            final boolean vertical = row.get("direction").getAsInt() == 1;
            final var owner = box("owner", "slider", "{\"slider_direction\":\"%s\",\"slider_inverted\":%s,\"slider_steps\":%d}"
                    .formatted(vertical ? "vertical" : "horizontal", row.get("reverse").getAsInt() != 0, row.get("steps").getAsInt()),
                    100, 200, 80, 60);
            final float coordinate = row.get("actualPointer").getAsFloat();
            assertEquals(row.get("fraction").getAsFloat(), NativeUiSlider.pointerFraction(owner,
                    vertical ? 0 : coordinate, vertical ? coordinate : 0));
        }
        final var geometry = JsonParser.parseString(Files.readString(directory.resolve("native-slider-geometry-probe-result.json"))).getAsJsonObject();
        for (final var entry : geometry.getAsJsonArray("rows")) {
            final var row = entry.getAsJsonObject();
            final boolean vertical = row.get("direction").getAsInt() == 1;
            final var thumb = box("thumb", "slider_box", "{}", 135, 42, 10, 16);
            final var owner = owner("{\"slider_direction\":\"%s\",\"slider_inverted\":%s,\"slider_value\":%s,\"slider_box_control\":\"thumb\"}"
                    .formatted(vertical ? "vertical" : "horizontal", row.get("reverse").getAsInt() != 0, row.get("fraction")), thumb);
            final var terms = row.getAsJsonArray("offsetTerms").get(vertical ? 1 : 0).getAsJsonArray();
            final float relative = terms.get(0).getAsJsonArray().get(1).getAsFloat();
            final float pixels = terms.get(1).getAsJsonArray().get(1).getAsFloat();
            final var placed = NativeUiSlider.apply(owner).children().getFirst().bounds();
            final float expected = vertical ? 20 + 30 - 8 + relative * 60 - pixels : 100 + 40 - 5 + relative * 80 - pixels;
            assertEquals(expected, vertical ? placed.y() : placed.x());
        }
    }

    private static NativeUiLayout.Box owner(final String properties, final NativeUiLayout.Box... children) {
        return box("owner", "slider", properties, 100, 20, 80, 60, children);
    }

    private static NativeUiLayout.Box box(final String name, final String type, final String properties,
                                            final float x, final float y, final float width, final float height,
                                            final NativeUiLayout.Box... children) {
        final var nodes = List.of(children).stream().map(NativeUiLayout.Box::node).toList();
        final var node = new UiScene.Node(name, type, JsonParser.parseString(properties).getAsJsonObject(), nodes, Integer.MIN_VALUE);
        final var bounds = new NativeUiLayout.Rect(x, y, width, height);
        return new NativeUiLayout.Box(node, bounds, new NativeUiLayout.Rect(0, 0, 1000, 1000),
                new NativeUiLayout.Size(width, height), bounds, 0, List.of(children));
    }
}
