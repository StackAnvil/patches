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

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks selected packs and readiness independently of cache, HTTP or packet transport. */
public final class PackSession<K> {
    private enum Stack { PENDING, SELECTED, EMPTY }

    private final Set<K> missing = ConcurrentHashMap.newKeySet();
    private final CompletableFuture<Void> loaded = new CompletableFuture<>();
    private volatile Stack stack = Stack.PENDING;

    public PackSession(Collection<K> requested) {
        missing.addAll(requested);
    }

    /** Ignore duplicate completions and cached packs outside the original offer. */
    public boolean accept(K key) {
        return missing.remove(key) && missing.isEmpty();
    }

    public void skip(K key) { missing.remove(key); }

    public void markStackReceived(boolean selected) {
        stack = selected ? Stack.SELECTED : Stack.EMPTY;
        if (!selected) finish();
    }

    public boolean hasReceivedStack() { return stack != Stack.PENDING; }
    public boolean hasEmptyStack() { return stack == Stack.EMPTY; }
    public void finish() { loaded.complete(null); }
    public void fail(Throwable error) { loaded.completeExceptionally(error); }
    public CompletableFuture<Void> loadedFuture() { return loaded; }
}
