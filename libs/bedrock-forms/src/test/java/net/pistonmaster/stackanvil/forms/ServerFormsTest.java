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

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServerFormsTest {

    @Test
    void defaultsKeepDisplayRowsAndRespectSelectedOptions() {
        final String form = """
                {"type":"custom_form","content":[
                  {"type":"header","text":"Player"},
                  {"type":"toggle","default":true},
                  {"type":"slider","min":-2},
                  {"type":"dropdown","options":["A","B"],"default":1}]}
                """;
        assertEquals("[null,true,-2,1]", ServerForms.responseValues(form, null));
        assertEquals("[null,false,3,0]", ServerForms.responseValues(form, "[null,false,3,0]"));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.responseValues(form, "[null,true,3,2]"));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.responseValues(form, "[true,3,0]"));
    }

    @Test
    void customSliderAnswersStayWithinTheDisplayedRange() {
        final String form = """
                {"type":"custom_form","content":[{"type":"slider","min":-2,"max":3.5}]}
                """;
        assertEquals("[-2]", ServerForms.responseValues(form, "[-2]"));
        assertEquals("[3.5]", ServerForms.responseValues(form, "[3.5]"));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.responseValues(form, "[-3]"));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.responseValues(form, "[4]"));
    }

    @Test
    void emptyChoiceListsHaveNoValidSelection() {
        final String form = """
                {"type":"custom_form","content":[{"type":"dropdown","options":[]}]}
                """;
        assertThrows(IllegalArgumentException.class, () -> ServerForms.responseValues(form, "[0]"));
    }

    @Test
    void actionAndModalAnswersUseDifferentWireTypes() {
        final var action = JsonParser.parseString("""
                {"type":"form","buttons":[{"text":"Go"}]}
                """).getAsJsonObject();
        final var modal = JsonParser.parseString("""
                {"type":"modal"}
                """).getAsJsonObject();
        assertEquals("0", ServerForms.response(action, new JsonPrimitive(0)));
        assertEquals("false", ServerForms.response(modal, new JsonPrimitive(false)));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.response(action, new JsonPrimitive(0.5)));
        assertThrows(IllegalArgumentException.class, () -> ServerForms.response(modal, new JsonPrimitive("false")));
    }
}
