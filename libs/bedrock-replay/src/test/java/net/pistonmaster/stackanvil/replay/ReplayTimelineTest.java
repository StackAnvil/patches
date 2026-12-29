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

package net.pistonmaster.stackanvil.replay;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class ReplayTimelineTest {
    @Test
    void roundTripsGameplayAndOmitsLoginPackets(@TempDir Path directory) throws Exception {
        final Path path = directory.resolve("scene.sbr");
        try (var journal = new PacketJournal(path, 123)) {
            journal.append(false, new byte[] {1, 42});
            journal.append(true, new byte[] {11, 12});
        }
        final var entries = PacketJournal.read(path, 123);
        assertEquals(1, entries.size());
        assertEquals(11, entries.getFirst().id());
        final var playback = new ReplayTimeline(entries, 100, entries.getFirst().nanos());
        final List<byte[]> output = new ArrayList<>();
        assertTrue(playback.advance(100, output::add));
        assertArrayEquals(new byte[] {11, 12}, output.getFirst());
    }

    @Test
    void waitsForTheRequestedSubchunkAndPreservesTheFollowingDelay() {
        final var position = new ReplayTimeline.Position(0, 3, 5, 7);
        final var timeline = new ReplayTimeline(List.of(
                new PacketJournal.Entry(true, 10, new byte[] {(byte) 0xae, 1}),
                new PacketJournal.Entry(true, 15, new byte[] {12})), 0, 0,
                entry -> new ReplayTimeline.Batch(Set.of(position), Set.of(position)));
        final List<Integer> ids = new ArrayList<>();
        assertFalse(timeline.advance(10, packet -> fail()));
        timeline.request(position);
        assertFalse(timeline.advance(100, packet -> ids.add(PacketJournal.packetId(packet))));
        assertFalse(timeline.advance(104, packet -> fail()));
        assertTrue(timeline.advance(105, packet -> ids.add(PacketJournal.packetId(packet))));
        assertEquals(List.of(174, 12), ids);
    }
}
