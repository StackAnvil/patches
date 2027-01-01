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
package net.pistonmaster.stackanvil.forms;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

final class DataDrivenScreenTest {
    @Test
    void laterPackReplacesLayoutForSameIdentifier() {
        String layout = """
                {"minecraft:ui-root":{"description":{"identifier":"demo"},"layout":[
                  {"component":"Form.Button","attribs":{"label":"LABEL"}}]}}
                """;
        var low = Map.of("ddui/root/screen.json", layout.replace("LABEL", "first").getBytes(StandardCharsets.UTF_8));
        var high = Map.of("ddui/root/screen.json", layout.replace("LABEL", "second").getBytes(StandardCharsets.UTF_8));
        var form = new DataDrivenScreen(List.of(low, high)).resolve("demo", null, (store, key, path) -> null, text -> text);
        assertEquals("second", ((DataDrivenScreen.Button) form.controls().getFirst()).label());
    }

    @Test
    void incompleteOverrideKeepsTheLowerPacksScreen() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"minecraft:form_text","attribs":{"type":"header","text":"Inventory"}}]
                """), pack("{}")));

        var form = screens.resolve("menu", null, new FormDataStore()::get, text -> text);
        assertNotNull(form);
        assertEquals("Inventory", form.title());
    }

    @Test
    void fragmentsPreserveTextOrderAndRelativeButtonActionsWithoutOpeningUnknownComponents() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"Context","attribs":{"data":{"$path":"$.menu.box"}},"children":[
                  {"children":[
                    {"text":"Choose an item"},
                    {"children":[{"component":"Form.Button","attribs":{"label":"Buy","onClick":{"$relativePath":"$.buy.action"}}}]}
                  ]},
                  {"component":"Unknown","children":[{"component":"Form.Button","attribs":{"label":"Hidden"}}]},
                  {"component":"Form.Button","attribs":{"label":"Cancel"}}
                ]}]
                """)));

        var controls = screens.resolve("menu", null, new FormDataStore()::get, text -> text).controls();
        assertEquals(3, controls.size());
        assertEquals("Choose an item", assertInstanceOf(DataDrivenScreen.Text.class, controls.getFirst()).text());
        var buy = assertInstanceOf(DataDrivenScreen.Button.class, controls.get(1));
        assertEquals("Buy", buy.label());
        assertEquals(new DataDrivenScreen.Binding("menu", "box", "buy"), buy.action());
        assertEquals("Cancel", assertInstanceOf(DataDrivenScreen.Button.class, controls.getLast()).label());
    }

    @Test
    void collectionLengthUpdatesTheSliderRangeButCannotBePressedOrWritten() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"Context","attribs":{"data":{"$path":"$.menu.box"}},"children":[
                  {"component":"Form.Slider","attribs":{"maxValue":{"$relativePath":"$.choices.length"},
                    "onChange":{"$relativePath":"$.choices.length"}}},
                  {"component":"Form.Button","attribs":{"onClick":{"$relativePath":"$.choices.length"}}},
                  {"component":"Form.Button","attribs":{"onClick":{"$relativePath":"$.choices.unknown"}}}
                ]}]
                """)));
        var store = new FormDataStore();
        for (int length : List.of(3, 1)) {
            store.put("menu.box.choices.length", length, 0);
            var controls = screens.resolve("menu", null, store::get, text -> text).controls();
            var slider = assertInstanceOf(DataDrivenScreen.Slider.class, controls.getFirst());
            assertEquals(length, slider.max());
            assertNull(slider.binding());
            assertNull(assertInstanceOf(DataDrivenScreen.Button.class, controls.get(1)).action());
            assertNull(assertInstanceOf(DataDrivenScreen.Button.class, controls.get(2)).action());
        }
    }

    @Test
    void dropdownsKeepTheSameOrderedValuesAndActionForLiteralAndBoundOptions() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"minecraft:form_dropdown","attribs":{
                    "options":[{"label":"North","value":12},{"label":"South","value":-3,"description":"way.south"}],
                    "value":-3,"onChange":{"$path":"$.menu.box.direction.setNumber"}}},
                 {"component":"minecraft:form_dropdown","attribs":{
                    "options":{"$path":"$.menu.box.choices.getObjectArray"},
                    "value":-3,"onChange":{"$path":"$.menu.box.direction.setNumber"}}}]
                """)));

        var controls = screens.resolve("menu", null, (store, property, path) ->
                Map.of("length", 2, "1", Map.of("label", "South", "value", -3, "description", "way.south"),
                        "0", Map.of("label", "North", "value", 12)), text -> "way.south".equals(text) ? "Towards the docks" : text).controls();
        var dropdown = assertInstanceOf(DataDrivenScreen.Dropdown.class, controls.getFirst());
        assertEquals(List.of(new DataDrivenScreen.Option("North", 12), new DataDrivenScreen.Option("South", -3, "Towards the docks")), dropdown.options());
        assertEquals(-3, dropdown.value());
        assertEquals(new DataDrivenScreen.Binding("menu", "box", "direction"), dropdown.binding());
        assertEquals(dropdown, controls.get(1));
    }

    @Test
    void malformedPathsCannotRedirectAnActionOrHideLaterControls() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"minecraft:context","attribs":{"data":{"$path":"$.menu.box"}},"children":[
                  {"component":"minecraft:form_button","attribs":{"label":"Invalid","onClick":{"$relativePath":"x.buy.action"}}},
                  {"component":"minecraft:form_button","attribs":{"label":"Empty","onClick":{"$relativePath":""}}},
                  {"component":"minecraft:form_button","attribs":{"label":"Missing","onClick":{"$path":null}}},
                  {"component":null},
                  {"component":"minecraft:form_button","attribs":{"label":"Valid","onClick":{"$relativePath":"$.buy.action"}}}
                ]}]
                """)));

        var controls = screens.resolve("menu", null, new FormDataStore()::get, text -> text).controls();
        assertEquals(4, controls.size());
        for (int i = 0; i < 3; i++) {
            assertNull(assertInstanceOf(DataDrivenScreen.Button.class, controls.get(i)).action());
        }
        assertEquals(new DataDrivenScreen.Binding("menu", "box", "buy"),
                assertInstanceOf(DataDrivenScreen.Button.class, controls.get(3)).action());
    }

    @Test
    void readsInlinePanelControlsWithoutInventingServerBindings() {
        var screens = new DataDrivenScreen(List.of(pack("""
                [{"component":"minecraft:form.panel","style_id":"modalForm","children":[
                  {"component":"minecraft:form.text","text":"Options"},
                  {"component":"minecraft:form.spacing"},
                  {"component":"minecraft:form.close_button"},
                  {"component":"minecraft:primitive_checkbox","checked":true},
                  {"component":"minecraft:primitive_checkbox","checked":false},
                  {"component":"minecraft:form.textfield","label":"Note","value":"Draft"}
                ]}]
                """)));

        var form = screens.resolve("menu", null, new FormDataStore()::get, text -> text);
        assertEquals("modalForm", form.colorMode());
        assertNull(form.close());
        assertEquals(List.of(
                new DataDrivenScreen.Text("Options", false, ""),
                new DataDrivenScreen.Spacing(),
                new DataDrivenScreen.Toggle("", "", null, true, false),
                new DataDrivenScreen.Toggle("", "", null, false, false),
                new DataDrivenScreen.TextField("Note", "", null, "Draft", false)
        ), form.controls());
    }

    private static Map<String, byte[]> pack(String layout) {
        String json = """
                {"minecraft:ui-root":{"description":{"identifier":"menu"},"layout":%s}}
                """.formatted(layout);
        return Map.of("ddui/root/menu.json", json.getBytes(StandardCharsets.UTF_8));
    }
}
