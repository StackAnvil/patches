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

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Counts unfinished starts, releasing each slot before downstream callbacks run. */
public final class BedrockParticlePending {
    private final AtomicInteger count = new AtomicInteger();
    private final int limit;

    public BedrockParticlePending(final int limit) {
        this.limit = limit;
    }

    public boolean acquire() {
        if (this.count.incrementAndGet() <= this.limit) return true;
        this.release();
        return false;
    }

    public void release() {
        this.count.decrementAndGet();
    }

    public void complete(final CompletableFuture<Boolean> started, final BooleanSupplier operation) {
        boolean success = false;
        RuntimeException failure = null;
        try {
            success = operation.getAsBoolean();
        } catch (RuntimeException invalid) {
            failure = invalid;
        } finally {
            this.release();
        }
        if (failure == null) started.complete(success);
        else started.completeExceptionally(failure);
    }
}
