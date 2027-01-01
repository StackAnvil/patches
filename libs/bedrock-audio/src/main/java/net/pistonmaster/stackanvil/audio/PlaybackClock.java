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

package net.pistonmaster.stackanvil.audio;

/** Integrates pitch and pause changes before a decoded stream becomes available. */
public final class PlaybackClock {
    private long last;
    private double elapsed;
    private boolean paused;
    private float pitch;

    public PlaybackClock(long start, float pitch, boolean paused) {
        this.last = start;
        this.pitch = pitch;
        this.paused = paused;
    }

    public void advance(long now) {
        if (now - last <= 0) return;
        if (!paused) elapsed += (now - last) * (double) pitch / 1_000_000_000D;
        last = now;
    }

    /** Effective command time, bounded below by the scheduled start. */
    public long time() { return last; }

    public void paused(boolean value) { paused = value; }
    public boolean paused() { return paused; }
    public void pitch(float value) { pitch = value; }
    public float pitch() { return pitch; }

    /** Consume the offset before a seek or the first playback. */
    public double drain() {
        double seconds = elapsed;
        elapsed = 0;
        return seconds;
    }
}
