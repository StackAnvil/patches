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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Tracks queued, encodable and in-flight sections across changes of packet origin. */
public final class SubChunkRequests<T, B> {
    private final PriorityQueue<T> ready;
    private final Set<T> queued = new HashSet<>();
    private final Set<T> pending = new HashSet<>();
    private B origin;

    public SubChunkRequests(Comparator<T> priority) {
        this.ready = new PriorityQueue<>(priority);
    }

    public void enqueue(T position) {
        if (!pending.contains(position) && queued.add(position)) ready.add(position);
    }

    public void reprioritize() {
        ready.clear();
        ready.addAll(queued);
    }

    public void forget(Predicate<T> matches) {
        ready.removeIf(matches);
        queued.removeIf(matches);
        pending.removeIf(matches);
    }

    /** Keep distant offsets until a teleport changes the packet origin. */
    public void prepare(B base, Predicate<T> inRange, Predicate<T> encodable) {
        queued.removeIf(inRange.negate());
        if (!base.equals(origin)) {
            origin = base;
            reprioritize();
        }
        ready.removeIf(position -> !queued.contains(position) || !encodable.test(position));
    }

    public List<T> take(int limit, BooleanSupplier hasTime) {
        if (limit <= 0) throw new IllegalArgumentException("Expected a positive packet limit");
        List<T> batch = new ArrayList<>(Math.min(limit, ready.size()));
        while (!ready.isEmpty() && batch.size() < limit && (batch.isEmpty() || hasTime.getAsBoolean())) {
            T position = ready.remove();
            queued.remove(position);
            batch.add(position);
        }
        pending.addAll(batch);
        return batch;
    }

    public boolean hasReady() { return !ready.isEmpty(); }
    public boolean pending(T position) { return pending.contains(position); }
    public boolean complete(T position) { return pending.remove(position); }
    public int queuedCount() { return queued.size(); }
    public int pendingCount() { return pending.size(); }
    public boolean isEmpty() { return queued.isEmpty() && pending.isEmpty(); }
}
