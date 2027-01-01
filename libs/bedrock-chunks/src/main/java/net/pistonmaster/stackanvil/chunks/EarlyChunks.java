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
package net.pistonmaster.stackanvil.chunks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Level chunks that arrived outside the load range before the next chunk center update.
 * A server can send the chunk at a teleport destination just before the teleport and its publisher update.
 * DonutSMP does this on join and never sends the chunk again, so dropping it leaves the player's own chunk empty.
 */
public class EarlyChunks {

    /** A publisher update covers at most a few teleport destinations, so a small bound keeps stale data out. */
    public static final int MAX_CHUNKS = 64;

    private final Map<Long, byte[]> packets = new LinkedHashMap<>();

    public void keep(final int chunkX, final int chunkZ, final byte[] packet) {
        final long key = ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
        this.packets.remove(key); // A newer copy of the same chunk replaces the older one and becomes the newest entry.
        this.packets.put(key, packet);
        final Iterator<Long> oldest = this.packets.keySet().iterator();
        while (this.packets.size() > MAX_CHUNKS) {
            oldest.next();
            oldest.remove();
        }
    }

    /** Returns the kept packets now inside the load range in arrival order and forgets every kept packet. */
    public List<byte[]> takeLoadable(final LoadRange range) {
        final List<byte[]> loadable = this.takeNewlyLoadable(range);
        this.packets.clear();
        return loadable;
    }

    /** Radius increases can release nearby chunks before the next center update. */
    public List<byte[]> takeNewlyLoadable(final LoadRange range) {
        final List<byte[]> loadable = new ArrayList<>();
        final Iterator<Map.Entry<Long, byte[]>> entries = this.packets.entrySet().iterator();
        while (entries.hasNext()) {
            final Map.Entry<Long, byte[]> entry = entries.next();
            if (range.contains((int) (entry.getKey() >> 32), entry.getKey().intValue())) {
                loadable.add(entry.getValue());
                entries.remove();
            }
        }
        return loadable;
    }

    @FunctionalInterface
    public interface LoadRange {
        boolean contains(int chunkX, int chunkZ);
    }

}
