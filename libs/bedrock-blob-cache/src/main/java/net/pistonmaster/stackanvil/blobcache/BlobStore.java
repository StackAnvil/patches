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
package net.pistonmaster.stackanvil.blobcache;

import java.util.LinkedHashMap;

/** Byte-bounded store for a session. Pending readers retain their own inputs across eviction. */
public final class BlobStore {
    private final long maximum;
    private final LinkedHashMap<Long, byte[]> blobs = new LinkedHashMap<>(16, .75F, true);
    private long size;

    public BlobStore(long maximum) {
        if (maximum < 0) throw new IllegalArgumentException("Negative blob budget");
        this.maximum = maximum;
    }

    public boolean contains(long id) {
        return blobs.containsKey(id);
    }

    public byte[] read(long id) {
        final byte[] value = blobs.get(id);
        return value == null ? null : value.clone();
    }

    public void put(long id, byte[] payload) {
        if (payload.length > maximum || payload.length == 0) return;
        final byte[] previous = blobs.put(id, payload.clone());
        if (previous != null) size -= previous.length;
        size += payload.length;
        while (size > maximum) size -= blobs.pollFirstEntry().getValue().length;
    }
}
