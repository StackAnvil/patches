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

package net.pistonmaster.stackanvil.animation;

import java.util.function.Supplier;

/** A single playback instance. Evaluate expressions only when their phase is active. */
public final class PlaybackClock {
    private final float length;
    private final boolean loop;
    private final boolean hold;
    private float previousElapsed = Float.NaN;
    private float clock;
    private float eventTime = -1;
    private float delay = Float.NaN;
    private boolean completed;

    public PlaybackClock(final float length, final boolean loop, final boolean hold) {
        this.length = length;
        this.loop = loop;
        this.hold = hold;
    }

    public float time() {
        return this.clock;
    }

    public boolean completed() {
        return this.completed;
    }

    public boolean stopped() {
        return !this.loop && !this.hold && this.clock > this.length;
    }

    /** Return NaN for a repeated sample, so a second render does not advance the clock. */
    public float begin(final float time) {
        if (!Float.isFinite(time) || time == this.previousElapsed) return Float.NaN;
        if (time < this.previousElapsed) {
            this.previousElapsed = Float.NaN;
            this.clock = 0;
            this.eventTime = -1;
            this.delay = Float.NaN;
            this.completed = false;
        }
        final float delta = Float.isNaN(this.previousElapsed) ? time : time - this.previousElapsed;
        this.previousElapsed = time;
        return delta;
    }

    /** A delay that reaches exactly zero retains the full delta. */
    public float activeDelta(final float delta, final Supplier<Float> startDelay) {
        if (Float.isNaN(this.delay)) this.delay = Math.max(0, startDelay.get());
        if (this.delay > 0) {
            this.delay -= delta;
            if (this.delay < 0) return -this.delay;
        }
        return this.delay > 0 ? Float.NaN : delta;
    }

    public void advance(final float next, final Supplier<Float> loopDelay) {
        this.clock = next;
        if (this.clock >= this.length) {
            this.completed = true;
            this.delay = 0;
        }
        if (this.hold) this.clock = Math.min(this.clock, this.length);
        else if (this.loop && this.completed) {
            this.delay = Math.max(0, loopDelay.get());
            if (this.clock > this.length) {
                this.eventTime = -1;
                this.clock %= this.length;
            }
        }
    }

    public boolean crosses(final float time) {
        return this.eventTime < time && time <= this.clock;
    }

    public void finishEvents() {
        this.eventTime = this.clock;
    }
}
