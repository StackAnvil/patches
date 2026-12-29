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

import java.util.function.BooleanSupplier;

/** Action bars expire independently of title resets and clears. */
public final class ActionBarState {
    private boolean visible;

    public enum Change { SHOW, CLEAR, NONE }

    public Change update(String text, BooleanSupplier resolve) {
        if (text.isEmpty()) return Change.NONE;
        boolean wasVisible = visible;
        visible = resolve.getAsBoolean();
        return visible ? Change.SHOW : wasVisible ? Change.CLEAR : Change.NONE;
    }
}
