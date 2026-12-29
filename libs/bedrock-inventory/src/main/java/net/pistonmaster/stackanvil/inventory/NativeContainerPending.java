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

package net.pistonmaster.stackanvil.inventory;

/**
 * A bounded presentation waits for actual contents of this menu object, never a future reusable
 * menu number.
 */
public final class NativeContainerPending<C, M, P> {
    private final C connection;
    private final M menu;
    private final int menuId;
    private final long sequence;
    private final long since;
    private final long deadline;
    private P presentation;

    public NativeContainerPending(
            final C connection,
            final M menu,
            final int menuId,
            final long sequence,
            final long now,
            final P presentation) {
        if (connection == null || menu == null || presentation == null || sequence <= 0 || now < 0)
            throw new IllegalArgumentException("Invalid pending native menu");
        this.connection = connection;
        this.menu = menu;
        this.menuId = menuId;
        this.sequence = sequence;
        this.since = now;
        this.deadline = Math.addExact(now, 100);
        this.presentation = presentation;
    }

    public boolean current(
            final C connection,
            final M menu,
            final int menuId,
            final long sequence,
            final long now) {
        return this.presentation != null
                && this.connection == connection
                && this.menu == menu
                && this.menuId == menuId
                && this.sequence == sequence
                && now < this.deadline;
    }

    public boolean awaiting(
            final C connection,
            final M menu,
            final int menuId,
            final long sequence,
            final long now,
            final long limit) {
        return this.current(connection, menu, menuId, sequence, now) && now - this.since < limit;
    }

    public P contents(
            final C connection,
            final M menu,
            final int menuId,
            final long sequence,
            final long now) {
        if (!this.current(connection, menu, menuId, sequence, now)) {
            this.presentation = null;
            return null;
        }
        final P result = this.presentation;
        this.presentation = null;
        return result;
    }
}
