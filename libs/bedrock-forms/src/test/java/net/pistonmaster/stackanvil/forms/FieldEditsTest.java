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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class FieldEditsTest {
    @Test
    void reopenedFormDoesNotReuseAnEditAcknowledgedAfterReopening() {
        var original = new FieldEdits<String, String>(1, "form", 0);
        long inFlight = original.edit("name", "a");
        var reopened = new FieldEdits<String, String>(1, "form", 0);
        assertTrue(reopened.update(1, "accepted", inFlight));

        long next = reopened.edit("name", "ab");
        assertTrue(next > inFlight);
        assertTrue(reopened.update(1, "refresh", inFlight));
        assertEquals("ab", reopened.value("name", "a"));
    }

    @Test
    void delayedAcknowledgementPreservesNewerLocalEdit() {
        var edits = new FieldEdits<String, String>(1, "form", 0);
        long old = edits.edit("name", "a");
        long latest = edits.edit("name", "ab");
        assertTrue(edits.update(1, "first", old));
        assertEquals("ab", edits.value("name", "a"));
        assertTrue(edits.update(1, "second", latest));
        assertFalse(edits.update(1, "first", old));
        assertEquals("accepted", edits.value("name", "accepted"));
        var store = new FormDataStore();
        store.put("menu.list.length", 1, 0);
        store.put("menu.list[0].name", "old", 0xFFFFFFFEL);
        assertEquals(0, store.set("menu", "list[0]", "name", "new").count());
        assertEquals(Map.of("length", 1, "0", Map.of("name", "new")), store.get("menu", "list", ""));
    }
}
