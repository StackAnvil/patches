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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TimedEffectTest {
    @Test
    void expiresDelayedEffectsAndPreservesIndefiniteDuration() {
        final var boost = new TimedEffect(1, 0, 10, 4, -1, 0, -1, 0);
        assertEquals(6, boost.adjustedDuration(8));
        assertEquals(0, boost.adjustedDuration(15));
        assertEquals(-1, new TimedEffect(1, 0, -1, 4, -1, 0, -1, 0).adjustedDuration(15));
    }
}
