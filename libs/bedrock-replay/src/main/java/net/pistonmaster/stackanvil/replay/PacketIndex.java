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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Index an ordered journal without copying packet payloads. Treat the underlying bytes as read-only. */
public final class PacketIndex {
    public record Key(boolean clientbound, int id) {}

    private final List<PacketJournal.Entry> entries;
    private final Map<Key, List<PacketJournal.Entry>> packets = new HashMap<>();

    public PacketIndex(final List<PacketJournal.Entry> entries) {
        this.entries = List.copyOf(entries);
        long previous = 0;
        for (final var entry : this.entries) {
            if (entry.nanos() < previous) throw new IllegalArgumentException("Unordered packet journal");
            previous = entry.nanos();
            final Key key = new Key(entry.clientbound(), entry.id());
            this.packets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
        }
        this.packets.replaceAll((key, values) -> List.copyOf(values));
    }

    public List<PacketJournal.Entry> packets(final boolean clientbound, final int id) {
        return this.packets.getOrDefault(new Key(clientbound, id), List.of());
    }

    /** Return the first offset at or after the requested time, or the entry count at EOF. */
    public int seek(final long nanos) {
        int low = 0;
        int high = this.entries.size();
        while (low < high) {
            final int mid = (low + high) >>> 1;
            if (this.entries.get(mid).nanos() < nanos) low = mid + 1;
            else high = mid;
        }
        return low;
    }

    public List<PacketJournal.Entry> between(final long from, final long until, final Predicate<PacketJournal.Entry> include) {
        if (from > until) throw new IllegalArgumentException("Reversed packet interval");
        return this.entries.subList(this.seek(from), this.seek(until)).stream().filter(include).toList();
    }
}
