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
package net.pistonmaster.stackanvil.skins;

import org.junit.jupiter.api.Test;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class SkinTransferTest {
    @Test
    void wrongPlayerInvalidatesAnIncompleteTransfer() {
        var transfer = new SkinTransfer();
        UUID player = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        assertNull(transfer.accept(player, id, true, 2, 0, new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> transfer.accept(UUID.randomUUID(), id, true, 2, 1, new byte[]{2}));
        assertThrows(IllegalArgumentException.class, () -> transfer.accept(player, id, true, 2, 1, new byte[]{2}));
        assertArrayEquals(new byte[]{3}, transfer.accept(player, id, false, 1, 0, new byte[]{3}));
    }
}
