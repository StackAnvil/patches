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
package net.pistonmaster.stackanvil.molang;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class QueryContextTest {
    @Test
    void resolvesMissingQueriesAgainAfterTheFrameChanges() throws Exception {
        var context = new QueryContext();
        var base = Map.of("life_time", 4F);
        assertNull(context.resolve(base, "speed"));
        var frame = QueryContext.overlay(base, Map.of("speed", 3F));
        assertEquals(3F, context.resolve(frame, "speed"));
        assertEquals(4F, QueryContext.evaluate("life_time", context.resolve(frame, "life_time"), List.of(), 0, 7, 0, 0, null));
        assertEquals(7F, QueryContext.evaluate("life_time", null, List.of(), 0, 7, 0, 0, null));
        assertEquals(PacketVariables.hash("name"), PacketVariables.hash("name\0ignored"));
        assertThrows(IOException.class, () -> PacketVariables.parse("{}"));
    }
}
