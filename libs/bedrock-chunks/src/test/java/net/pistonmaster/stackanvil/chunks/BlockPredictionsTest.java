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
package net.pistonmaster.stackanvil.chunks;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class BlockPredictionsTest {
    @Test
    void supportUpdateDoesNotConfirmChainedPlacement() {
        var predictions = new BlockPredictions<Integer>();
        predictions.add(1, 10, 11, 0);
        predictions.add(2, 11, 12, 0);
        predictions.observeUpdates(List.of(11), 0);
        assertEquals(1, predictions.pollAcknowledgement(50_000_000L));
        assertEquals(-1, predictions.pollAcknowledgement(60_000_000L));
        assertEquals(2, predictions.pollAcknowledgement(1_000_000_000L));
    }
}
