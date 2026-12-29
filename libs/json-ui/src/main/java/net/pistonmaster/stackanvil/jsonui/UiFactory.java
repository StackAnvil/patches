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
package net.pistonmaster.stackanvil.jsonui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/** Retained factory children with unique creation IDs, even when a name is reused. */
public final class UiFactory<T> {
    private final List<T> instances = new ArrayList<>();
    private final int limit;
    private final Function<T, String> name;
    private final ToLongFunction<T> id;
    private long nextId;

    public UiFactory(int limit, Function<T, String> name, ToLongFunction<T> id) {
        this.limit = limit;
        this.name = name;
        this.id = id;
    }

    public T create(boolean exclusive, LongFunction<T> make) {
        long next = Math.incrementExact(nextId);
        T instance = make.apply(next);
        if (id.applyAsLong(instance) != next) throw new IllegalArgumentException("Invalid UI factory instance identity");
        String key = name.apply(instance);
        if (exclusive) instances.removeIf(child -> name.apply(child).equals(key));
        if (instances.size() >= limit) throw new IllegalArgumentException("UI factory exceeds its instance limit");
        nextId = next;
        instances.add(instance);
        return instance;
    }

    public List<T> instances() { return List.copyOf(instances); }

    public boolean retire(long creation) {
        return instances.removeIf(child -> id.applyAsLong(child) == creation);
    }
}
