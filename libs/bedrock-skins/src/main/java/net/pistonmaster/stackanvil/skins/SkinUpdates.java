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
package net.pistonmaster.stackanvil.skins;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** Bounded wire snapshots for a single connection, drained after channel negotiation. */
public final class SkinUpdates<T> {
    public static final int MAX_PENDING_RECORDS = 10000;
    public static final long MAX_PENDING_BYTES = 128L * 1024 * 1024;
    private final Deque<T> pending = new ArrayDeque<>();
    private final ToIntFunction<T> size;
    private long bytes;
    private boolean personasDisabled;
    private boolean customSkinsDisabled;

    public SkinUpdates(ToIntFunction<T> size) {
        this.size = size;
    }

    public void setRestrictions(final boolean personasDisabled, final boolean customSkinsDisabled) {
        this.personasDisabled = personasDisabled;
        this.customSkinsDisabled = customSkinsDisabled;
    }

    public boolean restricted(boolean persona, boolean trusted) {
        return persona ? personasDisabled : customSkinsDisabled && !trusted;
    }

    public void add(T update, Consumer<T> discarded) {
        int length = size.applyAsInt(update);
        if (length < 0) throw new IllegalArgumentException("Invalid snapshot length");
        pending.addLast(update);
        bytes += length;
        while (bytes > MAX_PENDING_BYTES || pending.size() > MAX_PENDING_RECORDS) {
            T oldest = pending.removeFirst();
            bytes -= size.applyAsInt(oldest);
            discarded.accept(oldest);
        }
    }

    public void flush(Consumer<T> send) {
        while (!pending.isEmpty()) {
            T update = pending.getFirst();
            send.accept(update);
            bytes -= size.applyAsInt(update);
            pending.removeFirst();
        }
    }
}
