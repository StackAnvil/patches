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

package net.pistonmaster.stackanvil.particles;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BedrockParticlePendingTest {
    @Test
    void releasesBeforeReentrantCachedStartsAcquireTheirNextSlot() {
        final var pending = new BedrockParticlePending(32);
        for (int i = 0; i < 31; i++) assertTrue(pending.acquire());
        final var completed = new AtomicInteger();
        class Starts {
            void next() {
                assertTrue(pending.acquire());
                final var started = new CompletableFuture<Boolean>();
                final var next = started.thenRun(() -> {
                    if (completed.incrementAndGet() < 128) this.next();
                });
                pending.complete(started, () -> true);
                next.join();
            }
        }
        new Starts().next();
        assertEquals(128, completed.get());
        assertTrue(pending.acquire());
        assertFalse(pending.acquire());
    }

    @Test
    void releasesBeforeFailureAndRejectedStartCallbacks() {
        final var pending = new BedrockParticlePending(1);
        final var failure = new IllegalStateException();
        final var failed = new CompletableFuture<Boolean>();
        assertTrue(pending.acquire());
        final var observed = failed.handle((_, error) -> {
            assertSame(failure, error);
            assertTrue(pending.acquire());
            return true;
        });
        pending.complete(failed, () -> { throw failure; });
        assertTrue(observed.join());
        assertFalse(pending.acquire());

        final var rejected = new CompletableFuture<Boolean>();
        final var retried = rejected.thenApply(result -> {
            assertFalse(result);
            return pending.acquire();
        });
        pending.complete(rejected, () -> false);
        assertTrue(retried.join());
        assertFalse(pending.acquire());
    }
}
