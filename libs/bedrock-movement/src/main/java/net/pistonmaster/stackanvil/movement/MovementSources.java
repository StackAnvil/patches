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
package net.pistonmaster.stackanvil.movement;

/** Prediction history and interpolation for a single actor lifetime. */
public final class MovementSources<P> {
    public record Interpolation<P>(P target, int positionSteps, int rotationSteps, int headSteps, boolean mustComplete) {}
    private record QueuedTarget<P>(P target, int steps) {}

    private final Interpolation<P> empty;
    private P historyPosition;
    private Interpolation<P> interpolation;
    private QueuedTarget<P> queued;
    private boolean disabled;

    public MovementSources(P zero, P initialHistory) {
        this.empty = new Interpolation<>(zero, 0, 0, 0, false);
        this.interpolation = this.empty;
        this.historyPosition = initialHistory;
    }

    public Interpolation<P> interpolation() { return this.interpolation; }
    public P history(boolean eligible) { return eligible && !this.disabled ? this.historyPosition : null; }

    public void movePlayer(final P target) {
        this.interpolation = new Interpolation<>(target, 3, 3, 3, this.interpolation.mustComplete);
    }

    public void receive(P position, boolean clear, boolean predict, long duration, int flags, boolean headRotation) {
        if (clear) {
            this.interpolation = this.empty;
            return;
        }
        if (predict && !this.disabled) {
            this.historyPosition = position;
            return;
        }
        final int steps = Long.compareUnsigned(duration, 3) < 0 ? 3 : (int) duration;
        final boolean forced = (flags & 8) != 0;
        var current = this.interpolation;
        if (!forced && current.mustComplete && current.positionSteps != 0) {
            this.queued = new QueuedTarget<>(position, steps);
        } else {
            current = new Interpolation<>(position, steps, steps, 0, forced);
            this.queued = null;
        }
        if (headRotation) {
            current = new Interpolation<>(current.target, current.positionSteps, 3, 3, current.mustComplete);
        }
        this.interpolation = current;
    }

    /** Normal interpolation, queued target and prediction-input phases, before collision gathering. */
    public void beforePhysics(final P position, boolean predictionComponent, boolean clientPredicted) {
        final var current = this.interpolation;
        this.interpolation = new Interpolation<>(current.target, decrement(current.positionSteps),
                decrement(current.rotationSteps), decrement(current.headSteps), current.mustComplete);
        if (this.queued != null) {
            if (this.interpolation.mustComplete && this.interpolation.positionSteps != 0) {
                this.queued = new QueuedTarget<>(this.queued.target, Math.max(2, this.queued.steps) - 1);
            } else {
                this.interpolation = new Interpolation<>(this.queued.target, this.queued.steps, this.queued.steps, 0, false);
                this.queued = null;
            }
        }
        if (predictionComponent) {
            if (clientPredicted) {
                this.disabled = true;
                this.historyPosition = null;
                this.interpolation = this.empty;
                this.queued = null;
            } else {
                if (this.disabled) {
                    this.historyPosition = position;
                }
                this.disabled = false;
            }
        }
    }

    private static int decrement(final int value) {
        return value > 0 ? value - 1 : value;
    }
}
