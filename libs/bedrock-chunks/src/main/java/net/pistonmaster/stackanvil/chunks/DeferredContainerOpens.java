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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/** ContainerOpen packets that wait for the subchunk at their position, in arrival order. */
public final class DeferredContainerOpens {

    private final Map<SubChunk, List<byte[]>> opens = new LinkedHashMap<>();

    public void defer(final int chunkX, final int subChunkY, final int chunkZ, final byte[] packet) {
        this.opens.computeIfAbsent(new SubChunk(chunkX, subChunkY, chunkZ), key -> new ArrayList<>()).add(packet);
    }

    /** Removes and returns the opens of this chunk whose subchunk has loaded. */
    public List<byte[]> takeLoaded(final int chunkX, final int chunkZ, final IntPredicate loadedSubChunk) {
        if (this.opens.isEmpty()) {
            return List.of();
        }
        final List<byte[]> loaded = new ArrayList<>();
        final var iterator = this.opens.entrySet().iterator();
        while (iterator.hasNext()) {
            final var entry = iterator.next();
            final SubChunk subChunk = entry.getKey();
            if (subChunk.chunkX == chunkX && subChunk.chunkZ == chunkZ && loadedSubChunk.test(subChunk.subChunkY)) {
                loaded.addAll(entry.getValue());
                iterator.remove();
            }
        }
        return loaded;
    }

    /** Native drops a deferred open when its chunk is no longer the one it waited for. */
    public void forgetChunk(final int chunkX, final int chunkZ) {
        this.opens.keySet().removeIf(subChunk -> subChunk.chunkX == chunkX && subChunk.chunkZ == chunkZ);
    }

    /** Native erases a queued open when its subchunk reports an unloaded state. */
    public void forgetSubChunk(final int chunkX, final int subChunkY, final int chunkZ) {
        this.opens.remove(new SubChunk(chunkX, subChunkY, chunkZ));
    }

    private record SubChunk(int chunkX, int subChunkY, int chunkZ) {
    }

}
