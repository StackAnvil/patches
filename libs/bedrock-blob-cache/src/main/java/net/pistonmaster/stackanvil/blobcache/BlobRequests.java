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

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.ToLongFunction;

/** One event loop owns each session. The host owns storage and the content hash. */
public final class BlobRequests {
    private final Map<Long, CompletableFuture<byte[]>> pending = new HashMap<>();
    private final List<Long> missing = new ArrayList<>();
    private final List<Long> acked = new ArrayList<>();
    private final LongPredicate present;
    private final LongFunction<byte[]> load;

    public BlobRequests(LongPredicate present, LongFunction<byte[]> load) {
        this.present = present;
        this.load = load;
    }

    public void flush(BiConsumer<List<Long>, List<Long>> send) {
        if (missing.isEmpty() && acked.isEmpty()) return;
        final var misses = missing.subList(0, Math.min(1024, missing.size()));
        final var hits = acked.subList(0, Math.min(1024, acked.size()));
        send.accept(List.copyOf(misses), List.copyOf(hits));
        misses.clear();
        hits.clear();
    }

    public void accept(Map<Long, byte[]> blobs, ToLongFunction<byte[]> hashOf, BiConsumer<Long, byte[]> store) {
        // Validate the entire packet before waking any chunk readers.
        blobs.forEach((hash, blob) -> {
            if (!this.pending.containsKey(hash.longValue())) {
                throw new IllegalStateException("Received unexpected blob: " + hash);
            }
            final long expectedHash = hashOf.applyAsLong(blob);
            if (hash != expectedHash) {
                throw new IllegalStateException("Received blob with unexpected hash: " + hash + " != " + expectedHash);
            }
        });
        blobs.forEach((hash, blob) -> {
            store.accept(hash, blob);
            this.acked.add(hash.longValue());
            this.pending.remove(hash.longValue()).complete(blob);
        });
    }

    public CompletableFuture<byte[]> getBlob(final boolean acknowledge, final long... hashes) {
        final List<CompletableFuture<byte[]>> waiting = new ArrayList<>();
        for (long hash : hashes) {
            if (this.present.test(hash)) {
                waiting.add(CompletableFuture.completedFuture(this.load.apply(hash)));
                if (acknowledge) {
                    this.acked.add(hash);
                }
                continue;
            }

            // Each section can have many readers. Share the request, not a chain of callbacks.
            CompletableFuture<byte[]> request = this.pending.get(hash);
            if (request == null) {
                request = new CompletableFuture<>();
                this.pending.put(hash, request);
                if (acknowledge) {
                    this.missing.add(hash);
                }
            }
            waiting.add(request);
        }
        return CompletableFuture.allOf(waiting.toArray(CompletableFuture[]::new)).thenApply(ignored -> {
            final ByteArrayOutputStream output = new ByteArrayOutputStream();
            for (final var part : waiting) output.writeBytes(part.join());
            return output.toByteArray();
        });
    }
}
