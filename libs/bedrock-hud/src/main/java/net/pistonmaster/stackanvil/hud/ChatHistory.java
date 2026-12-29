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

import java.util.ArrayList;
import java.util.List;

/** Only advance animation IDs when the host can render the candidate history. */
public final class ChatHistory<T> {
    private List<T> entries = List.of();
    private long nextId;

    public long nextId() {
        return this.nextId + 1;
    }

    public List<T> preview(final T entry) {
        final var next = new ArrayList<>(this.entries);
        next.add(entry);
        if (next.size() > 15) next.removeFirst();
        return List.copyOf(next);
    }

    public void append(final T entry) {
        this.entries = this.preview(entry);
        this.nextId++;
    }
}
