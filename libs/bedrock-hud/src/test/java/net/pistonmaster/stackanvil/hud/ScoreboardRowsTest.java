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
package net.pistonmaster.stackanvil.hud;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

final class ScoreboardRowsTest {
    @Test
    void clearsBothPreviousOwnersBeforePublishingSwappedProfiles() {
        var names = new HashMap<>(Map.of(1, "a", 2, "b"));
        var events = new ArrayList<String>();
        ScoreboardRows.refresh(List.of(1, 2), names::get, names::get, i -> names.put(i, i == 1 ? "b" : "a"),
                i -> true, events::add, i -> fail("Unexpected reset"), i -> events.add("+" + names.get(i)));
        assertEquals(List.of("a", "b", "+b", "+a"), events);
    }
}
