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
package net.pistonmaster.stackanvil.hud;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public final class Waypoints<T> {
    public enum Action { ADD, REMOVE, UPDATE, UNKNOWN }
    public record Change<T>(UUID group, Action action, boolean full, UnaryOperator<T> merge) {}

    private final Map<UUID, T> waypoints = new LinkedHashMap<>();

    public Map<UUID, T> waypoints() {
        return Collections.unmodifiableMap(this.waypoints);
    }

    public boolean apply(final Iterable<Change<T>> updates, final Consumer<Map<UUID, T>> observer) {
        final var removed = new HashSet<UUID>();
        boolean changed = false;
        boolean pending = false;
        for (final Change<T> update : updates) {
            if (update.action() == Action.ADD && update.full() && removed.contains(update.group())) {
                // Native removal destroys the group's visual interpolation state, even within one packet.
                observer.accept(Collections.unmodifiableMap(new LinkedHashMap<>(this.waypoints)));
                removed.clear();
                pending = false;
            }
            if (this.apply(update)) {
                changed = true;
                pending = true;
                if (update.action() == Action.REMOVE) {
                    removed.add(update.group());
                }
            }
        }
        if (pending) {
            observer.accept(Collections.unmodifiableMap(new LinkedHashMap<>(this.waypoints)));
        }
        return changed;
    }

    public boolean apply(final Change<T> update) {
        final T previous = this.waypoints.get(update.group());
        switch (update.action()) {
            case ADD -> {
                // Native creates a group only from a complete Add; partial or duplicate Adds change nothing.
                if (previous != null || !update.full()) {
                    return false;
                }
                this.waypoints.put(update.group(), update.merge().apply(null));
                return true;
            }
            case REMOVE -> {
                return this.waypoints.remove(update.group()) != null;
            }
            case UPDATE -> {
                if (previous == null) {
                    return false;
                }
                final T next = update.merge().apply(previous);
                if (next.equals(previous)) {
                    return false;
                }
                this.waypoints.put(update.group(), next);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public void clear() {
        this.waypoints.clear();
    }

}
