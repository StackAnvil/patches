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

/** Native unsigned input clocks bound to the connection's monotonically increasing physics frames. */
public record MovementCorrectionTiming(long serverTick, long inputTick, long inputFrame, long historyStartTick, long followingFrame) {

    public MovementCorrectionTiming {
        if (inputFrame < 0 || followingFrame < -1) {
            throw new IllegalArgumentException("Invalid correction frame binding");
        }
    }

    /** The receiver queues into the following snapshot, capped at the newest retained snapshot. */
    public Placement locate(final long oldestFrame, final long completedFrame) {
        return this.locate(oldestFrame, completedFrame, false);
    }

    /** Explicit velocity commands clamp old clocks to the oldest retained native input. */
    public Placement locateMotion(final long oldestFrame, final long completedFrame) {
        return this.locate(oldestFrame, completedFrame, true);
    }

    private Placement locate(final long oldestFrame, final long completedFrame, final boolean clampExpired) {
        if (this.serverTick == 0 || oldestFrame < 0 || completedFrame < oldestFrame || this.inputFrame > completedFrame) {
            return null;
        }
        final long age = this.inputTick - this.historyStartTick;
        final long oldest = Long.compareUnsigned(age, this.inputFrame) <= 0
                ? Math.max(oldestFrame, this.inputFrame - age) : oldestFrame;
        if (oldest > completedFrame) {
            return null;
        }
        final long clock = this.inputTick + completedFrame - this.inputFrame;
        final long firstTick = this.inputTick + oldest - this.inputFrame;
        final long serverTick = clampExpired && Long.compareUnsigned(this.serverTick, firstTick) < 0 ? firstTick : this.serverTick;
        if (Long.compareUnsigned(serverTick, firstTick) < 0) {
            return null;
        }
        if (serverTick == clock) {
            return completedFrame == Long.MAX_VALUE ? null : new Placement(completedFrame + 1, true, true);
        }
        final long offset = serverTick - firstTick;
        final long last = completedFrame - oldest;
        // Cap before adding one: unsigned MAX_VALUE must not wrap back to the oldest frame.
        final long target = Long.compareUnsigned(offset, last) < 0 && this.followingFrame >= oldest && this.followingFrame <= completedFrame
                ? this.followingFrame : Long.compareUnsigned(offset, last) >= 0 ? completedFrame : oldest + offset + 1;
        return new Placement(target, Long.compareUnsigned(serverTick, clock) < 0, false);
    }

    public record Placement(long frame, boolean dirty, boolean pending) { }

}
