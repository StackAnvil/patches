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
package net.pistonmaster.stackanvil.structures;

import java.util.function.Function;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Structure blocks that wait for a saved template query, keyed by structure name. */
public final class TemplateQueries<P, C> {

    private static final int MAX_PENDING_PER_NAME = 16;
    private static final int MAX_PENDING_NAMES = 16;
    private final Map<String, Deque<Request<P, C>>> pending = new HashMap<>();

    public boolean add(final String name, final P position, final C chunk) {
        if (chunk == null) {
            return false;
        }
        if (!this.pending.containsKey(name) && this.pending.size() >= MAX_PENDING_NAMES) {
            // Replies carry only the name. Evicting a request could redirect its reply
            // to a later preview that reuses the same name.
            return false;
        }
        final Deque<Request<P, C>> requests = this.pending.computeIfAbsent(name, key -> new ArrayDeque<>());
        if (requests.size() >= MAX_PENDING_PER_NAME) {
            return false;
        }
        requests.addLast(new Request<>(position, new WeakReference<>(chunk)));
        return true;
    }

    public P complete(final String name, final Function<P, C> lookup) {
        final Deque<Request<P, C>> requests = this.pending.get(name);
        if (requests == null) {
            return null;
        }
        // Replies identify only the name. Consume one request even when its chunk has since unloaded.
        final Request<P, C> request = requests.removeFirst();
        if (requests.isEmpty()) {
            this.pending.remove(name);
        }
        final P position = request.position();
        final C chunk = lookup.apply(position);
        return chunk != null && request.chunk().refersTo(chunk) ? position : null;
    }

    private record Request<P, C>(P position, WeakReference<C> chunk) {
    }

}
