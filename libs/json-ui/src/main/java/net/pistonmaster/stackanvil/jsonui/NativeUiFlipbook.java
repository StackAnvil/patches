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

package net.pistonmaster.stackanvil.jsonui;

/** Native image flipbooks consume at most one frame interval per update. */
public final class NativeUiFlipbook {
    private final float interval;
    private final int count;
    private final boolean looping, reversible, vertical;
    private float elapsed, frame;
    private boolean reversed;

    public NativeUiFlipbook(final float fps, final int count, final boolean looping, final boolean reversible, final boolean vertical) {
        this.interval = 1 / Math.max(.1F, fps);
        this.count = count;
        this.looping = looping;
        this.reversible = reversible;
        this.vertical = vertical;
    }

    public boolean advance(final float delta) {
        final float next = this.frame + 1;
        if (next >= this.count && !this.looping) return false;
        this.elapsed += delta;
        if (this.elapsed >= this.interval) {
            this.elapsed -= this.interval;
            this.frame = next;
            if (next >= this.count) {
                this.frame = 0;
                if (this.reversible) this.reversed = !this.reversed;
            }
        }
        return true;
    }

    public void reset() {
        // The target reset clears the frame clock, but retains the current direction.
        this.elapsed = this.frame = 0;
    }

    public float position() { return this.reversed ? this.count - this.frame - 1 : this.frame; }
    public int frames() { return this.count; }
    public boolean vertical() { return this.vertical; }
}
