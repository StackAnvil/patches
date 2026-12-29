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
package net.pistonmaster.stackanvil.packs;

import java.security.MessageDigest;
import java.util.Arrays;

public class PackDownload<T> {

    private static final int MAX_PENDING_REQUESTS = 100;

    private final byte[] hash;
    private final boolean premium;
    private final T type;
    private final long chunkSize;
    private final boolean[] receivedChunks;
    private final byte[] data;
    private int remainingChunks;
    private int nextRequest;
    private int pendingRequests;

    public PackDownload(final byte[] hash, final boolean premium, final T type, final long chunkSize, final boolean[] receivedChunks, final byte[] data) {
        this.hash = hash;
        this.premium = premium;
        this.type = type;
        this.chunkSize = chunkSize;
        this.receivedChunks = receivedChunks;
        this.data = data;
        for (final boolean received : receivedChunks) {
            if (!received) {
                this.remainingChunks++;
            }
        }
    }

    /** Returns the next index to send, or -1 until another request can be issued. */
    public int nextChunkRequest() {
        while (this.pendingRequests < MAX_PENDING_REQUESTS && this.nextRequest < this.receivedChunks.length) {
            final int index = this.nextRequest++;
            if (!this.receivedChunks[index]) {
                this.pendingRequests++;
                return index;
            }
        }
        return -1;
    }

    /** Copies one chunk without hashing or inflating the complete archive. */
    public boolean acceptDataChunk(final long chunk, final byte[] data) {
        if (chunk < 0 || chunk >= this.receivedChunks.length) {
            throw new IllegalStateException("Received out of bounds chunk");
        }
        final int index = Math.toIntExact(chunk);
        if (this.receivedChunks[index]) {
            throw new IllegalStateException("Received duplicate chunk");
        }

        final int offset = Math.toIntExact(chunk * this.chunkSize);
        final long expected = Math.min(this.chunkSize, this.data.length - offset);
        if (data.length != expected) {
            throw new IndexOutOfBoundsException("Expected " + expected + " bytes for chunk " + chunk + ", got " + data.length);
        }
        System.arraycopy(data, 0, this.data, offset, data.length);
        this.receivedChunks[index] = true;
        if (index < this.nextRequest) {
            this.pendingRequests--;
        }
        return --this.remainingChunks == 0;
    }

    public boolean isComplete() {
        return this.remainingChunks == 0;
    }

    public byte[] hash() {
        return this.hash;
    }

    public boolean premium() {
        return this.premium;
    }

    public T type() {
        return this.type;
    }

    public long chunkSize() {
        return this.chunkSize;
    }

    public boolean[] receivedChunks() {
        return this.receivedChunks;
    }

    public byte[] data() {
        return this.data;
    }

    public void verify() {
        if (!this.isComplete()) throw new IllegalStateException("Resource pack data is incomplete");
        try {
            final MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            final byte[] hash = sha256.digest(this.data);
            if (!Arrays.equals(hash, this.hash)) {
                throw new IllegalStateException("Hash mismatch");
            }
        } catch (final Throwable e) {
            throw new RuntimeException("Failed to verify data hash", e);
        }

    }
}
