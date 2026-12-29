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
package net.pistonmaster.stackanvil.inventory;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** One in-flight input, with separately acknowledged requests and a shared timeout. */
public final class PendingRequests<T> {
    private final Map<Integer, T> requests = new HashMap<>();
    private int counter = -1;
    private long started;

    public int nextId() {
        return this.counter -= 2;
    }

    public void begin(final List<T> batch, final ToIntFunction<T> id, final Predicate<T> valid, final long now) {
        if (!this.requests.isEmpty() || batch.isEmpty()) throw new IllegalStateException("An inventory request batch cannot start");
        final Map<Integer, T> pending = new HashMap<>();
        for (final T request : batch) {
            if (!valid.test(request) || pending.putIfAbsent(id.applyAsInt(request), request) != null) {
                throw new IllegalArgumentException("A request batch requires distinct predictions and a supported action sequence");
            }
        }
        this.requests.putAll(pending);
        this.started = now;
    }

    public void restart(final long now) {
        this.started = now;
    }

    public boolean expired(final long now, final long timeout) {
        return now - this.started >= timeout;
    }

    public boolean isEmpty() { return this.requests.isEmpty(); }
    public int size() { return this.requests.size(); }
    public T get(final int id) { return this.requests.get(id); }
    public boolean containsKey(final int id) { return this.requests.containsKey(id); }
    public Collection<T> values() { return List.copyOf(this.requests.values()); }
    public T remove(final int id) { return this.requests.remove(id); }

    public void clear() {
        this.requests.clear();
        this.started = 0;
    }
}
