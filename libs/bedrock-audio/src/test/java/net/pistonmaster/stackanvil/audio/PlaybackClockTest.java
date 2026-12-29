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
package net.pistonmaster.stackanvil.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PlaybackClockTest {
    @Test
    void pausesExcludeDecodeTimeAndSeeksDrainOnlyOnce() {
        var clock = new PlaybackClock(0, 2F, false);
        clock.advance(500_000_000L);
        clock.paused(true);
        clock.advance(1_500_000_000L);
        clock.paused(false);
        clock.pitch(.5F);
        clock.advance(2_500_000_000L);
        assertEquals(1.5, clock.drain());
        assertEquals(0, clock.drain());
    }
}
