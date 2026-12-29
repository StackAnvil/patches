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
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class WaypointsTest {
    @Test
    void removeAndReaddPublishesAnIntermediateEmptySnapshot() {
        var waypoints = new Waypoints<String>();
        var id = UUID.randomUUID();
        var add = new Waypoints.Change<String>(id, Waypoints.Action.ADD, true, previous -> "new");
        waypoints.apply(add);
        var frames = new ArrayList<Map<UUID, String>>();
        waypoints.apply(List.of(new Waypoints.Change<>(id, Waypoints.Action.REMOVE, false, value -> value), add), frames::add);
        assertEquals(List.of(Map.of(), Map.of(id, "new")), frames);
    }
}
