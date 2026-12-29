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
package net.pistonmaster.stackanvil.palettes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.function.ToIntFunction;

/** Preserve both serialized equality and native object identity across colliding IDs. */
public final class RuntimePalette<T> {
    private final Map<Integer, T> states;
    private final Map<Object, Integer> identifiers;
    private final Map<T, Integer> registeredIdentifiers;
    private final List<Registration<T>> registrations;

    public RuntimePalette(final List<T> palette, final ToIntFunction<T> hash) {
        this.states = new HashMap<>(palette.size());
        final Map<Object, Integer> identifiers = new HashMap<>();
        final Map<T, Integer> registeredIdentifiers = new IdentityHashMap<>();
        final List<Registration<T>> registrations = new ArrayList<>(palette.size());
        for (int index = 0; index < palette.size(); index++) {
            final T state = palette.get(index);
            int identifier = hash != null ? hash.applyAsInt(state) : index;
            while (hash != null && this.states.containsKey(identifier)) {
                identifier++;
            }
            this.states.put(identifier, state);
            identifiers.put(state, identifier);
            registeredIdentifiers.put(state, identifier);
            registrations.add(new Registration<>(identifier, state));
        }
        this.identifiers = Map.copyOf(identifiers);
        this.registeredIdentifiers = Collections.unmodifiableMap(registeredIdentifiers);
        this.registrations = List.copyOf(registrations);
    }

    public T state(final int identifier) {
        return this.states.get(identifier);
    }

    public int identifier(final Object state) {
        return state != null ? this.identifiers.getOrDefault(state, -1) : -1;
    }

    /** Resolve an owned native state object without collapsing equal serialized states. */
    public int registeredIdentifier(final T state) {
        return this.registeredIdentifiers.getOrDefault(state, -1);
    }

    public List<Registration<T>> registrations() {
        return this.registrations;
    }

    public record Registration<T>(int identifier, T state) { }
}
