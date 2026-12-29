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
package net.pistonmaster.stackanvil.containers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TradeSessionTest {
    @Test
    void stockRefreshSuppressesDuplicateOfferConsumption() {
        var trades = new TradeSession();
        trades.begin(7, 42, 3, 5, true);
        trades.offersReplaced();
        assertNull(trades.respond(6, true, false));
        var response = trades.respond(7, true, false);
        assertFalse(response.changed());
        assertTrue(response.continueQuickMove());
        assertFalse(trades.busy());
    }
}
