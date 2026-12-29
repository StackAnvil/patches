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
package net.pistonmaster.stackanvil.packs;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class PackSessionTest {
    @Test
    void duplicateDownloadDoesNotFinishAnotherPack() throws Exception {
        var session = new PackSession<>(List.of("base", "overlay"));
        session.markStackReceived(true);
        assertFalse(session.accept("base"));
        assertFalse(session.accept("base"));
        assertFalse(session.loadedFuture().isDone());
        assertTrue(session.accept("overlay"));
        session.finish();
        assertTrue(session.loadedFuture().isDone());
        assertEquals(List.of("a", "b", "c"), PackOrder.topToBottom(List.of("c", "a"), List.of("b"), List.of("a")));
    }
}
