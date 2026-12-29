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

/** Stack operations needed to simulate placement without mutating the caller's slots. */
public interface InventoryStack<T extends InventoryStack<T>> {

    int amount();

    void setAmount(int amount);

    boolean isEmpty();

    boolean isDifferent(T other);

    T copy();

    T emptyStack();

    /** A null or zero identifier means the server has not confirmed this stack yet. */
    Integer netId();

    int itemLockMode();

    Object tag();

}
