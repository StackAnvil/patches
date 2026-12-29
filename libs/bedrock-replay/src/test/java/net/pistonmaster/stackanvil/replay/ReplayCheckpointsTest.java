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
package net.pistonmaster.stackanvil.replay;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ReplayCheckpointsTest {
    @Test
    void seekingRestoresWorldAndRemainingPacketDelay() {
        var timeline = new ReplayTimeline(List.of(new PacketJournal.Entry(true, 10, new byte[]{2}),
                new PacketJournal.Entry(true, 20, new byte[]{3})), 100, 0);
        var points = new ReplayCheckpoints<Integer>(timeline, 2);
        var seen = new ArrayList<Integer>();
        timeline.advance(110, bytes -> seen.add((int) bytes[0]));
        points.save(10, 110, seen.size());
        timeline.advance(120, bytes -> seen.add((int) bytes[0]));
        assertEquals(10, points.seek(15, 200, count -> seen.subList(count, seen.size()).clear()));
        assertFalse(timeline.advance(209, bytes -> seen.add((int) bytes[0])));
        assertEquals(List.of(2), seen);
        assertTrue(timeline.advance(210, bytes -> seen.add((int) bytes[0])));
        assertEquals(List.of(2, 3), seen);
    }
}
