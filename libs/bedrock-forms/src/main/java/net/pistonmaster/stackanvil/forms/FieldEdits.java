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

package net.pistonmaster.stackanvil.forms;

import java.util.Map;
import java.util.HashMap;

public final class FieldEdits<B, F> {
    private final int screen;
    private final Map<B, Local> local = new HashMap<>();
    private F form;
    private long acknowledged;
    private long edits;

    public FieldEdits(int screen, F form, long acknowledged) {
        this.screen = screen;
        this.form = form;
        this.acknowledged = acknowledged;
        this.edits = acknowledged;
    }

    public int screen() { return this.screen; }

    public F form() { return this.form; }

    /** Applies a newer evaluation of the same screen. Older or reordered messages are ignored. */
    public boolean update(int screen, F form, long acknowledged) {
        if (screen != this.screen || form == null || acknowledged < this.acknowledged) return false;
        this.form = form;
        this.acknowledged = acknowledged;
        this.edits = Math.max(this.edits, acknowledged);
        this.local.values().removeIf(edit -> edit.number <= acknowledged);
        return true;
    }

    /** Records a local edit and returns its number for the backend. */
    public long edit(final B binding, final Object value) {
        final long number = ++this.edits;
        if (value != null) this.local.put(binding, new Local(value, number));
        return number;
    }

    /** The value to show: an unacknowledged local edit, else the evaluated form value. */
    public Object value(final B binding, final Object evaluated) {
        final Local edit = binding == null ? null : this.local.get(binding);
        return edit == null ? evaluated : edit.value;
    }

    private record Local(Object value, long number) {}
}
