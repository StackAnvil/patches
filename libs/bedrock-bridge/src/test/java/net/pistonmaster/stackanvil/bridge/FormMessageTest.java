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
package net.pistonmaster.stackanvil.bridge;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FormMessageTest {
    @Test
    void rejectsOverflowingFormIdsAndInvalidUtf8InsteadOfChangingTheMessage() {
        // A 33rd bit would wrap this id to zero and could answer a different form.
        final byte[] overflow = {1, 1, 1, -128, -128, -128, -128, 16, 2, '{', '}'};
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(1, ByteBuffer.wrap(overflow)));
        final byte[] malformed = {1, 1, 1, 0, 3, '"', -61, '"'};
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(1, ByteBuffer.wrap(malformed)));
    }

    @Test
    void settingsCanOpenBeforeANativeScreenContextExists() {
        final var value = new FormMessage(FormMessage.Channel.SERVER_SETTINGS, 0, -1, "{}");
        final byte[] bytes = value.encode(300);
        assertEquals(value, FormMessage.decode(FormMessage.Channel.SERVER_SETTINGS, 300, ByteBuffer.wrap(bytes)));
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(300, ByteBuffer.wrap(bytes)));
    }

    @Test
    void preservesMultibyteTextAndRejectsMismatchedOrTruncatedFrames() {
        final var value = new FormMessage(1, 128, "é");
        final byte[] bytes = value.encode(300);
        assertArrayEquals(new byte[]{1, -84, 2, 1, -128, 1, 2, -61, -87}, bytes);
        assertEquals(value, FormMessage.decode(300, ByteBuffer.wrap(bytes)));
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(301, ByteBuffer.wrap(bytes)));
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(300, ByteBuffer.wrap(Arrays.copyOf(bytes, 8))));
        assertThrows(IllegalArgumentException.class, () -> FormMessage.decode(300, ByteBuffer.wrap(Arrays.copyOf(bytes, 10))));
    }
}
