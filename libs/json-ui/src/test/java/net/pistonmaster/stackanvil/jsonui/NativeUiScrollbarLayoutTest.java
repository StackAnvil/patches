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
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiScrollbarLayoutTest {
    @Test
    void fittingScrollbarsReleaseTheirLayoutSpaceAtTheNativeBoundary() throws IOException {
        try (final var stream = getClass().getResourceAsStream("/native-scrollbar-visibility.json")) {
            assertNotNull(stream);
            final var fixture = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (final var entry : fixture.getAsJsonArray("cases")) {
                final var row = entry.getAsJsonObject();
                final boolean horizontal = row.get("orientation").getAsInt() == 1;
                final var scene = scene(scroll(horizontal, row.get("alwaysVisible").getAsBoolean(), row.get("contentExtent").getAsFloat()));
                final int extent = row.get("viewportExtent").getAsInt();
                final var box = solver().layout(scene.root(), extent, extent, Map.of());
                final var panel = NativeUiScroll.descendant(box, "bar");
                final var viewport = NativeUiScroll.descendant(box, "viewport");
                final var expected = row.getAsJsonArray("panelSize");
                assertEquals(expected.get(0).getAsFloat(), panel.bounds().width(), row.toString());
                assertEquals(expected.get(1).getAsFloat(), panel.bounds().height(), row.toString());
                final float reserved = row.get("panelVisible").getAsBoolean() ? 8 : 0;
                assertEquals(extent - reserved, horizontal ? viewport.bounds().height() : viewport.bounds().width(), row.toString());
            }
        }
    }

    @Test
    void resizeRestoresAuthoredScrollbarDimensionsWithoutChangingTheScene() {
        final var scene = scene(scroll(false, false, 210));
        final var solver = solver();
        final var panelNode = scene.root().children().getFirst().children().get(1);
        final var original = panelNode.properties().deepCopy();
        for (final int height : new int[]{200, 210, 220, 200}) {
            final var box = solver.layout(scene.root(), 210, height, Map.of());
            final var panel = NativeUiScroll.descendant(box, "bar");
            assertEquals(height < 210 ? 8 : 0, panel.bounds().width());
            assertEquals(height < 210 ? 202 : 210, NativeUiScroll.descendant(box, "viewport").bounds().width());
        }
        assertEquals(original, panelNode.properties());
    }

    @Test
    void identicalPanelNamesInOtherScrollViewsKeepTheirOwnVisibility() {
        final var root = node("root", "panel", "fill", "fill", scroll(false, false, 100), scroll(false, false, 600));
        final var box = solver().layout(scene(root).root(), 210, 210, Map.of());
        assertEquals(0, NativeUiScroll.descendant(box.children().getFirst(), "bar").bounds().width());
        assertEquals(8, NativeUiScroll.descendant(box.children().get(1), "bar").bounds().width());
    }

    @Test
    void fittingOuterScrollViewKeepsNestedScrollbarsVisibleAndUsesItsOwnAxis() {
        for (final boolean horizontal : new boolean[]{false, true}) {
            final var outer = scroll(false, false, 150);
            final var content = outer.getAsJsonArray("children").get(0).getAsJsonObject()
                .getAsJsonArray("children").get(0).getAsJsonObject()
                .getAsJsonArray("children").get(0).getAsJsonObject();
            final var nested = new JsonArray();
            nested.add(scroll(horizontal, false, 600));
            content.add("children", nested);
            final var box = solver().layout(scene(outer).root(), 210, 210, Map.of());
            final var outerBar = box.children().getFirst().children().get(1);
            final var inner = box.children().getFirst().children().getFirst().children().getFirst().children().getFirst();
            final var innerBar = inner.children().getFirst().children().get(1);
            assertEquals(0, outerBar.bounds().width());
            assertEquals(8, horizontal ? innerBar.bounds().height() : innerBar.bounds().width());
            assertFalse(NativeUiScroll.horizontal(box));
            assertEquals(0, NativeUiScroll.maximum(box));
            assertTrue(NativeUiScroll.maximum(inner) > 0);
            final var outerThumb = outerBar.children().getFirst().children().getFirst();
            final var innerThumb = innerBar.children().getFirst().children().getFirst();
            assertSame(outerThumb.node(), NativeUiScroll.model(box, 0).originalThumb().node());
            final var draws = NativeUiPresentation.draws(box, _ -> false);
            assertTrue(draws.stream().anyMatch(draw -> draw.box().node() == innerThumb.node()));
            assertFalse(draws.stream().anyMatch(draw -> draw.box().node() == outerThumb.node()));
        }
    }

    private static NativeUiLayout solver() {
        return new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0));
    }

    private static UiScene scene(final JsonObject root) {
        final var scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        return UiScene.parse(scene.toString(), Set.of());
    }

    private static JsonObject scroll(final boolean horizontal, final boolean always, final float extent) {
        final var content = node("content", "panel", horizontal ? extent : "fill", horizontal ? "fill" : extent);
        final var viewport = node("viewport", "panel", horizontal ? "fill" : "fill", horizontal ? "fill" : "fill", content);
        final var thumb = node("thumb", "scrollbar_box", horizontal ? 16 : 8, horizontal ? 8 : 16);
        thumb.addProperty("draggable", horizontal ? "horizontal" : "vertical");
        final var track = node("track", "scroll_track", horizontal ? "fill" : 8, horizontal ? 8 : "fill", thumb);
        final var panel = node("bar", "panel", horizontal ? "fill" : 8, horizontal ? 8 : "fill", track);
        final var stack = node("stack", "stack_panel", "fill", "fill", viewport, panel);
        stack.addProperty("orientation", horizontal ? "vertical" : "horizontal");
        final var scroll = node("view", "scroll_view", "fill", "fill", stack);
        scroll.addProperty("scroll_content", "content");
        scroll.addProperty("scroll_view_port", "viewport");
        scroll.addProperty("scrollbar_track", "track");
        scroll.addProperty("scrollbar_box", "thumb");
        scroll.addProperty("scroll_box_and_track_panel", "bar");
        scroll.addProperty("scrollbar_always_visible", always);
        return scroll;
    }

    private static JsonObject node(final String name, final String type, final Object width, final Object height, final JsonObject... children) {
        final var node = new JsonObject();
        node.addProperty("name", name);
        node.addProperty("type", type);
        node.addProperty("anchor_from", "top_left");
        node.addProperty("anchor_to", "top_left");
        final var size = new JsonArray();
        for (final Object value : new Object[]{width, height}) {
            if (value instanceof Number number) size.add(number);
            else size.add(value.toString());
        }
        node.add("size", size);
        final var nodes = new JsonArray();
        for (final var child : children) nodes.add(child);
        node.add("children", nodes);
        return node;
    }
}
