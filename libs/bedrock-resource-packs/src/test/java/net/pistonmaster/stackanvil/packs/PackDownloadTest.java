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
import java.security.MessageDigest;

import static org.junit.jupiter.api.Assertions.*;

final class PackDownloadTest {
    @Test
    void outOfOrderChunksVerifyAgainstCompleteArchive() throws Exception {
        byte[] bytes = {1, 2, 3};
        var hash = MessageDigest.getInstance("SHA-256").digest(bytes);
        var pack = new PackDownload<>(hash, false, "resources", 2, new boolean[2], new byte[3]);
        assertFalse(pack.acceptDataChunk(1, new byte[]{3}));
        assertThrows(IllegalStateException.class, pack::verify);
        assertThrows(IllegalStateException.class, () -> pack.acceptDataChunk(1, new byte[]{3}));
        assertTrue(pack.acceptDataChunk(0, new byte[]{1, 2}));
        pack.verify();
        assertArrayEquals(bytes, pack.data());
    }

    @Test
    void malformedChunksCannotOverwriteNeighborsOrCompleteAnArchiveWithHoles() {
        var pack = new PackDownload<>(new byte[32], false, "resources", 2, new boolean[3], new byte[5]);
        assertFalse(pack.acceptDataChunk(1, new byte[]{3, 4}));
        assertThrows(IndexOutOfBoundsException.class, () -> pack.acceptDataChunk(0, new byte[]{1, 2, 9}));
        assertThrows(IndexOutOfBoundsException.class, () -> pack.acceptDataChunk(0, new byte[]{1}));
        assertThrows(IndexOutOfBoundsException.class, () -> pack.acceptDataChunk(2, new byte[0]));
        assertArrayEquals(new byte[]{0, 0, 3, 4, 0}, pack.data());
        assertFalse(pack.acceptDataChunk(0, new byte[]{1, 2}));
        assertTrue(pack.acceptDataChunk(2, new byte[]{5}));
        assertArrayEquals(new byte[]{1, 2, 3, 4, 5}, pack.data());
    }
}
