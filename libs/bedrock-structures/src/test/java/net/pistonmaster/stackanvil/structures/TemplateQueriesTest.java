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
package net.pistonmaster.stackanvil.structures;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TemplateQueriesTest {
    @Test
    void lateReplyCannotTargetReloadedChunk() {
        var queries = new TemplateQueries<Integer, Object>();
        Object first = new Object();
        Object second = new Object();
        queries.add("house", 1, first);
        queries.add("house", 2, second);
        assertNull(queries.complete("house", pos -> second));
        assertEquals(2, queries.complete("house", pos -> second));
    }

    @Test
    void fullQueuePreservesReplyOrderForRepeatedNames() {
        var queries = new TemplateQueries<Integer, Object>();
        Object chunk = new Object();
        assertTrue(queries.add("house", 1, chunk));
        for (int i = 0; i < 16; i++) {
            queries.add("other" + i, i, chunk);
        }

        assertTrue(queries.add("house", 2, chunk));
        assertEquals(1, queries.complete("house", pos -> chunk));
        assertEquals(2, queries.complete("house", pos -> chunk));
        assertTrue(queries.add("castle", 3, chunk));
        assertEquals(3, queries.complete("castle", pos -> chunk));
    }
}
