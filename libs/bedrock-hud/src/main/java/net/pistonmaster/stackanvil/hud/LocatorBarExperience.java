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

package net.pistonmaster.stackanvil.hud;

/** Gives the experience bar the slot for five seconds after the observed level or progress changes. */
public final class LocatorBarExperience {
    private static final long DELAY_NANOS = 5_000_000_000L;
    private static final float EPSILON = Math.ulp(1F);

    private int level;
    private float progress;
    private long changed;
    private boolean recent;

    /** Native samples experience only when this check runs, so changes seen first in Creative count later. */
    public boolean showsLocator(final long now, final boolean creative, final int level, final float progress) {
        if (creative) return true;
        if (level != this.level) {
            this.level = level;
            this.stamp(now);
        }
        if (Math.abs(this.progress - progress) > EPSILON) {
            this.progress = progress;
            this.stamp(now);
        }
        return !this.recent || now - this.changed > DELAY_NANOS;
    }

    private void stamp(final long now) {
        this.changed = now;
        this.recent = true;
    }

    public void clear() {
        this.level = 0;
        this.progress = 0;
        this.recent = false;
    }
}
