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

/** Confirmed effect, exact history binding and the latest paired input clock. */
public record TimedEffect(int entityId, int type, int duration, long serverTick, long clientFrame, long inputTick, long inputFrame, long historyStartTick) {

    public TimedEffect {
        if (clientFrame < -1 || inputFrame < -1) {
            throw new IllegalArgumentException("Invalid movement effect context");
        }
    }

    public boolean isGlideBoost() {
        return this.type == 0;
    }

    /** Native command construction uses unsigned clock order and signed 32-bit duration arithmetic. */
    public int adjustedDuration(final long tick) {
        final int normalized = this.duration < -1 ? 0 : this.duration;
        if (normalized != -1 && Long.compareUnsigned(this.serverTick, tick) < 0) {
            return Math.max(0, (int) this.serverTick - (int) tick + normalized);
        }
        return normalized;
    }

    public boolean hasTiming() {
        return this.clientFrame >= 0 || this.duration <= 0 || this.hasInputClock();
    }

    private boolean hasInputClock() {
        return this.inputFrame >= 0;
    }

    /** Age a confirmed snapshot from its paired frame without inventing an evicted frame identity. */
    public int remainingAt(final long frame) {
        if (frame < 0) {
            return 0;
        }
        final long start;
        final int remaining;
        if (this.hasInputClock()) {
            start = this.inputFrame;
            remaining = this.adjustedDuration(this.inputTick);
        } else {
            start = this.clientFrame;
            remaining = this.duration < -1 ? 0 : this.duration;
            if (remaining == -1 && start < 0) {
                return -1;
            }
        }
        if (start < 0 || frame < start) {
            return 0;
        }
        return remaining == -1 ? -1 : (int) Math.max(0L, remaining - (frame - start));
    }

    public boolean activeAt(final long frame) {
        final int remaining = this.remainingAt(frame);
        return remaining == -1 || remaining > 0;
    }

}
