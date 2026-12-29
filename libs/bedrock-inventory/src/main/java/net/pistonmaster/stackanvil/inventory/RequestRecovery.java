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

public class RequestRecovery {

    private boolean active;
    private long startedAtNanos;
    private boolean inventoryRefreshed;
    private boolean cursorRefreshed;
    private boolean armorRequired;
    private boolean armorRefreshed;
    private boolean offhandRequired;
    private boolean offhandRefreshed;

    public void begin(final long now, final boolean armorRequired, final boolean offhandRequired) {
        this.active = true;
        this.startedAtNanos = now;
        this.inventoryRefreshed = false;
        this.cursorRefreshed = false;
        this.armorRequired = armorRequired;
        this.armorRefreshed = false;
        this.offhandRequired = offhandRequired;
        this.offhandRefreshed = false;
    }

    public boolean isActive() {
        return this.active;
    }

    public boolean hasTimedOut(final long now, final long timeoutNanos) {
        return this.isActive() && now - this.startedAtNanos >= timeoutNanos;
    }

    public boolean observe(final boolean inventory, final boolean cursor, final boolean armor, final boolean offhand,
                           final boolean fullContent, final int slot) {
        if (!this.isActive()) {
            return false;
        }
        if (fullContent && inventory) {
            this.inventoryRefreshed = true;
        }
        if (cursor && (fullContent || slot == 0)) {
            this.cursorRefreshed = true;
        }
        if (fullContent && armor) {
            this.armorRefreshed = true;
        }
        if (offhand && (fullContent || slot == 0)) {
            this.offhandRefreshed = true;
        }
        return this.inventoryRefreshed && this.cursorRefreshed
                && (!this.armorRequired || this.armorRefreshed)
                && (!this.offhandRequired || this.offhandRefreshed);
    }

    public void reset() {
        this.active = false;
        this.startedAtNanos = 0;
        this.inventoryRefreshed = false;
        this.cursorRefreshed = false;
        this.armorRequired = false;
        this.armorRefreshed = false;
        this.offhandRequired = false;
        this.offhandRefreshed = false;
    }

}
