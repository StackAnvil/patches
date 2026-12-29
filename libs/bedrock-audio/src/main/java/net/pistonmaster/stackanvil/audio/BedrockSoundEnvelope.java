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

/** Volume requests and fades remain relative to the selected sample's authored gain. */
public final class BedrockSoundEnvelope {
    private float start, target;
    private long begins;
    private double duration;

    public BedrockSoundEnvelope(final float volume) { this.set(volume); }

    public void set(final float volume) {
        this.start = this.target = finite(volume);
        this.duration = 0;
    }

    public void fade(final float seconds, final float volume, final long now) {
        final float next = finite(volume);
        if (!Float.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("Invalid sound fade duration");
        this.start = this.volume(now);
        this.target = next;
        this.begins = now;
        this.duration = seconds * 1_000_000_000D;
    }

    public float volume(final long now) {
        if (this.duration == 0) return this.target;
        final double amount = Math.clamp((now - this.begins) / this.duration, 0, 1);
        return (float) (this.start + (this.target - this.start) * amount);
    }

    private static float finite(final float volume) {
        if (!Float.isFinite(volume) || volume < 0) throw new IllegalArgumentException("Invalid sound volume");
        return volume;
    }
}
