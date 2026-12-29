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

package net.pistonmaster.stackanvil.particles;

import org.joml.Vector3f;

import java.util.OptionalLong;

/** Independent native dynamics and appearance counters, driven once per render frame. */
public final class BedrockParticleInterpolation {
    public static final int PC_FRAMES = 2;
    private final int frames;
    private int dynamics, lastDynamics, renders, lastRender;
    private long pending;

    public BedrockParticleInterpolation(final int frames) {
        if (frames < 1) throw new IllegalArgumentException("Invalid particle interpolation period");
        this.frames = frames;
        this.lastDynamics = this.lastRender = ~frames;
    }

    public static long elapsed(final long nanos) {
        return nanos < 101_000_000 ? Math.max(0, nanos) : 100_000_000;
    }

    public OptionalLong update(final long nanos) {
        this.pending += elapsed(nanos);
        if (++this.dynamics - this.lastDynamics < this.frames) return OptionalLong.empty();
        this.lastDynamics = this.dynamics;
        final long elapsed = this.pending;
        this.pending = 0;
        return OptionalLong.of(elapsed);
    }

    public Frame render(final boolean shortLived) {
        final boolean refresh = ++this.renders - this.lastRender >= this.frames;
        if (refresh) this.lastRender = this.renders;
        final boolean startup = this.lastRender < 2 || this.lastDynamics <= 1;
        return new Frame(refresh, startup && shortLived, !startup || shortLived,
                (float) (this.dynamics - this.lastDynamics) / this.frames,
                (float) (this.renders - this.lastRender) / this.frames);
    }

    public static float blend(final float previous, final float current, final float alpha) {
        return (current - previous) * alpha + previous;
    }

    public static Vector3f position(final Vector3f previous, final Vector3f current, final float alpha) {
        return new Vector3f(current).sub(previous).mul(alpha).add(previous);
    }

    public record Frame(boolean refresh, boolean force, boolean visible, float motionAlpha, float appearanceAlpha) {}
}
