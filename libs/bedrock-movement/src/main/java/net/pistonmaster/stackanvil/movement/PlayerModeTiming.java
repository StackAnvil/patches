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

/** Exact input bindings for a native tick-bound player event, including holes in retained history. */
public record PlayerModeTiming(long tick, long inputTick, long inputFrame, long historyStartTick,
                               long sourceFrame, long followingFrame) {

    public PlayerModeTiming {
        if (tick == 0 || inputFrame < 0 || sourceFrame < -1 || followingFrame < -1
                || sourceFrame > inputFrame || followingFrame > inputFrame
                || Long.compareUnsigned(tick, historyStartTick) < 0) {
            throw new IllegalArgumentException("Invalid player mode input binding");
        }
    }

    public MovementCorrectionTiming.Placement locate(final long oldest, final long completed) {
        if (oldest < 0 || completed < oldest || this.inputFrame > completed) {
            return null;
        }
        final long clock = this.inputTick + completed - this.inputFrame;
        final long firstTick = this.inputTick + oldest - this.inputFrame;
        if (Long.compareUnsigned(this.tick, firstTick) < 0) {
            return null;
        }
        if (this.tick == clock) {
            return completed == Long.MAX_VALUE ? null : new MovementCorrectionTiming.Placement(completed + 1, true, true);
        }
        // Do not invent a snapshot for a missing binding in already emitted auth input.
        long source = this.sourceFrame;
        long following = this.followingFrame;
        if (Long.compareUnsigned(this.tick, this.inputTick) > 0
                && Long.compareUnsigned(this.tick, clock) < 0) {
            source = this.inputFrame + (this.tick - this.inputTick);
            following = source + 1;
        } else if (this.tick == this.inputTick && completed > this.inputFrame) {
            source = this.inputFrame;
            following = source + 1;
        }
        if (source < oldest || source > completed) {
            return new MovementCorrectionTiming.Placement(completed, false, false);
        }
        if (following < oldest || following > completed) {
            return completed == Long.MAX_VALUE ? null : new MovementCorrectionTiming.Placement(completed + 1, true, true);
        }
        return new MovementCorrectionTiming.Placement(following, Long.compareUnsigned(this.tick, clock) < 0, false);
    }

}
