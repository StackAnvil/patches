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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class EmitterClockTest {
    @Test
    void aLoopSleepsThenDiscardsOvershootAndExpiresOnceWhenDetached() {
        final var events = new ArrayList<String>();
        final var clock = new EmitterClock(EmitterClock.Kind.LOOPING, () -> 1, () -> 1,
                null, null, (age, lifetime, delta) -> events.add("sample"));
        final Runnable update = () -> events.add("update");
        final Runnable restart = () -> events.add("restart");
        final Runnable expire = () -> events.add("expire");
        assertTrue(clock.advance(500_000_000L, true, true, update, restart, expire).emitting());
        assertFalse(clock.advance(900_000_000L, true, true, update, restart, expire).emitting());
        final var frame = clock.advance(800_000_000L, true, true, update, restart, expire);
        assertEquals(0, frame.current());
        assertFalse(clock.advance(1, false, false, update, restart, expire).emitting());
        clock.expire(expire);
        assertEquals(List.of("sample", "update", "sample", "update", "sample", "update",
                "restart", "sample", "expire", "update"), events);
    }
}
