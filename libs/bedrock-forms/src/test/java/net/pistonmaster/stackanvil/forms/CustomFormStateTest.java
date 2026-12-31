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

package net.pistonmaster.stackanvil.forms;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class CustomFormStateTest {
    @Test
    void editsValuesWithoutExposingMutableState() {
        final var state = new CustomFormState("""
                {"type":"custom_form","content":[{"type":"toggle","text":"Enabled"}]}
                """, """
                {"format":2,"inputs":[{"index":0,"type":"toggle","value":false}]}
                """);
        state.toggle(0);
        state.values().remove(0);
        assertTrue(state.responseValues().get(0).getAsBoolean());
        assertThrows(IllegalArgumentException.class, () -> state.select(0, 1));
    }

    @Test
    void multipleChoicesStayExpandedUntilTheHeaderCloses() {
        final var state = new CustomFormState("""
                {"type":"custom_form","content":[{"type":"multiselect","options":["A","B","C"]}]}
                """, """
                {"format":2,"inputs":[{"index":0,"type":"multiselect","options":["A","B","C"],"value":[2,0]}]}
                """);
        state.expand(0);
        state.select(0, 0);
        state.select(0, 1);
        assertTrue(state.expanded().contains(0));
        state.expand(0);
        assertTrue(state.expanded().isEmpty());
        assertEquals("[[1,2]]", state.responseValues().toString());
        assertThrows(IllegalArgumentException.class, () -> state.select(0, 3));
        state.expand(0);
        state.select(0, 2);
        state.select(0, 1);
        assertEquals("[[]]", state.responseValues().toString());
    }
}
