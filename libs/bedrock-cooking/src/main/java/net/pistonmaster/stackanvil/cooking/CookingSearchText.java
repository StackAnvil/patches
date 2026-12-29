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
package net.pistonmaster.stackanvil.cooking;

import java.util.Objects;

/** The furnace edit callback retains only the latest raw value until its controller is ready. */
public final class CookingSearchText {

    private String value = "";
    private String pending;

    /** Physical edit-box admission and connection ownership belong to the caller. */
    public void edit(final String text) {
        this.pending = Objects.requireNonNull(text);
    }

    public String value() {
        return this.value;
    }

    /** Returns whether the caller must apply the latest text to its model. Repeated equal edits still apply. */
    public boolean tick(final boolean ready) {
        if (!ready || this.pending == null) {
            return false;
        }
        this.value = this.pending;
        this.pending = null;
        return true;
    }

    /** A handled clear also requires the caller's native model-clear and settings effects. */
    public boolean clear(final boolean guarded, final int inputMode) {
        if (guarded && inputMode == 2) {
            return false;
        }
        this.value = "";
        this.pending = null;
        return true;
    }

}
