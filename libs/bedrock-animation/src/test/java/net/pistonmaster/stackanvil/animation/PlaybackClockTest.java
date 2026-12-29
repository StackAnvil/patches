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
package net.pistonmaster.stackanvil.animation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PlaybackClockTest {
    @Test
    void loopRearmsTimelineEvents() {
        var clock = new PlaybackClock(1, true, false);
        clock.advance(.75F, () -> 0F);
        assertTrue(clock.crosses(.25F));
        clock.finishEvents();
        assertFalse(clock.crosses(.25F));
        clock.advance(1.5F, () -> 0F);
        assertEquals(.5F, clock.time());
        assertTrue(clock.crosses(.25F));
    }
}
