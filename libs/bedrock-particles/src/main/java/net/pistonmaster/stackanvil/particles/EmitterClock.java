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

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/** One emitter's activation, sleep, restart and expiration state. Durations are sampled per cycle. */
public final class EmitterClock {
    public enum Kind { ONCE, LOOPING, DEFAULT }

    @FunctionalInterface
    public interface Sample {
        void bind(float age, float lifetime, float delta);
    }

    private final Kind kind;
    private final DoubleSupplier activeTime, sleepTime;
    private final BooleanSupplier activation, expiration;
    private final Sample sample;
    private long age, active = duration(1_000_000F), sleep;
    private boolean firstUpdate = true, expired, hadActor;

    /** A null activation selects automatic expiration for non-looping emitters. */
    public EmitterClock(Kind kind, DoubleSupplier activeTime, DoubleSupplier sleepTime,
                        BooleanSupplier activation, BooleanSupplier expiration, Sample sample) {
        this.kind = kind;
        this.activeTime = activeTime;
        this.sleepTime = sleepTime;
        this.activation = activation;
        this.expiration = expiration;
        this.sample = sample;
        configure();
    }

    private void configure() {
        if (kind == Kind.ONCE || kind == Kind.LOOPING) {
            this.active = duration((float) activeTime.getAsDouble());
            this.sleep = kind == Kind.LOOPING ? duration((float) sleepTime.getAsDouble()) : 0;
        }
    }

    public boolean expired() { return this.expired; }

    public Frame advance(final long nanos, final boolean actor, final boolean contextValid,
                  final Runnable update, final Runnable restart, final Runnable expirationEvent) {
        // The frame scheduler caps each incoming delta before accumulating scheduled updates.
        final long elapsed = nanos;
        final long previous = this.age;
        final boolean first = this.firstUpdate;
        this.age += elapsed;
        final float age = (float) this.age / 1_000_000_000F;
        final float lifetime = (float) this.active / 1_000_000_000F;
        sample.bind(age, lifetime, (float) elapsed / 1_000_000_000F);
        if (!contextValid || this.hadActor && !actor) this.expire(expirationEvent);
        this.hadActor |= actor;
        final boolean activated = (activation == null || activation.getAsBoolean())
                && (this.age <= this.active || this.firstUpdate);
        update.run();
        if (!this.expired) {
            if (this.age >= this.active + this.sleep) {
                this.configure();
                if (!actor || kind != Kind.LOOPING && activation == null) this.expire(expirationEvent);
                restart.run();
                // Native resets once per update, keeps particles, and discards overshoot.
                this.age = 0;
            }
            if (!this.expired && expiration != null && expiration.getAsBoolean())
                this.expire(expirationEvent);
        }
        final boolean emitting = activated && (!this.expired || this.firstUpdate);
        this.firstUpdate = false;
        // Molang context retains the age and duration sampled before a cycle restart.
        return new Frame(elapsed, age, lifetime, emitting, previous, this.age, first);
    }

    public void expire(final Runnable event) {
        if (this.expired) return;
        event.run();
        this.expired = true;
    }

    public static long duration(final float seconds) {
        final float nanos = seconds * 1_000_000_000F;
        // cvttss2si returns the signed minimum for an out-of-range conversion.
        return !Float.isFinite(nanos) || nanos >= 0x1p63F || nanos < -0x1p63F ? Long.MIN_VALUE : (long) nanos;
    }

    public record Frame(long nanos, float age, float lifetime, boolean emitting, long previous, long current, boolean first) {}
}
