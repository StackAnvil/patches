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

package net.pistonmaster.stackanvil.skins;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Correlates native confirmations with the actual Java connection and selection that requested them. */
public final class SkinConfirmations<O> {
    private Pending<O> pending;

    public synchronized CompletableFuture<Boolean> begin(final O owner, final UUID request) {
        final Pending<O> previous = this.pending;
        final var next = new Pending<>(owner, request, new CompletableFuture<Boolean>());
        this.pending = next;
        if (previous != null) previous.confirmation().complete(false);
        next.confirmation().completeOnTimeout(false, 45, TimeUnit.SECONDS);
        next.confirmation().whenComplete((_, _) -> this.remove(next));
        return next.confirmation();
    }

    public synchronized void complete(final O owner, final UUID request, final boolean confirmed) {
        final Pending<O> current = this.pending;
        if (current != null && current.owner() == owner && current.request().equals(request)) {
            this.pending = null;
            current.confirmation().complete(confirmed);
        }
    }

    public synchronized void disconnect(final O owner) {
        if (this.pending != null && this.pending.owner() == owner) {
            final Pending<O> previous = this.pending;
            this.pending = null;
            previous.confirmation().complete(false);
        }
    }

    private synchronized void remove(final Pending<O> completed) {
        if (this.pending == completed) this.pending = null;
    }

    private record Pending<O>(O owner, UUID request, CompletableFuture<Boolean> confirmation) {}
}
