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

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class PacketIndexTest {
    @Test
    void seeksToTheFirstPacketAtATiedTimestamp() {
        final var a = new PacketJournal.Entry(true, 10, new byte[]{7});
        final var b = new PacketJournal.Entry(false, 10, new byte[]{7});
        final var c = new PacketJournal.Entry(true, 20, new byte[]{7});
        final var index = new PacketIndex(List.of(a, b, c));
        assertEquals(List.of(a, c), index.packets(true, 7));
        assertEquals(List.of(a), index.between(10, 20, PacketJournal.Entry::clientbound));
        assertEquals(3, index.seek(21));
        assertThrows(IllegalArgumentException.class, () -> new PacketIndex(List.of(c, a)));
    }
}
