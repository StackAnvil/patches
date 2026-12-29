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

package net.pistonmaster.stackanvil.nethernet;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockLanDiscoveryTest {

    private static final InetSocketAddress RESPONDER = new InetSocketAddress("127.0.0.1", 7551);

    @Test
    void decodesRetailLayoutSevenCapabilitiesAndNonce() {
        final byte[] advertisement = advertisement(true, true, "example-nonce");
        final BedrockLanWorld world = BedrockLanDiscovery.readNetherNetAdvertisement(advertisement, 42, RESPONDER);

        assertNotNull(world);
        assertEquals(RESPONDER, world.responder());
        assertEquals(42, world.networkId());
        assertEquals(2193, world.protocol());
        assertEquals(1, world.players());
        assertEquals(8, world.maxPlayers());
        assertTrue(world.acceptsOnlineAuth());
        assertTrue(world.acceptsSelfSignedAuth());
        assertEquals("example-nonce", world.nonce());
    }

    @Test
    void rejectsUnverifiedOrTruncatedAdvertisements() {
        final byte[] valid = advertisement(true, true, "example-nonce");
        valid[0] = 6;
        assertNull(BedrockLanDiscovery.readNetherNetAdvertisement(valid, 42, RESPONDER));
        assertNull(BedrockLanDiscovery.readNetherNetAdvertisement(new byte[]{7, 50}, 42, RESPONDER));
        assertNull(BedrockLanDiscovery.readNetherNetAdvertisement(advertisement(false, false, ""), 42, RESPONDER));
    }

    private static byte[] advertisement(final boolean online, final boolean selfSigned, final String nonce) {
        final ByteBuf data = Unpooled.buffer();
        try {
            data.writeByte(7);
            writeString(data, "World");
            writeZigZag(data, 2193);
            writeString(data, "1.26.51");
            writeString(data, "Level");
            writeZigZag(data, 1);
            writeZigZag(data, 8);
            writeZigZag(data, 1);
            data.writeBoolean(false).writeBoolean(false).writeBoolean(online).writeBoolean(selfSigned);
            writeString(data, nonce);
            writeZigZag(data, 4);
            final byte[] bytes = new byte[data.readableBytes()];
            data.readBytes(bytes);
            return bytes;
        } finally {
            data.release();
        }
    }

    private static void writeString(final ByteBuf data, final String value) {
        final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(data, bytes.length);
        data.writeBytes(bytes);
    }

    private static void writeZigZag(final ByteBuf data, final int value) {
        writeVarInt(data, value << 1 ^ value >> 31);
    }

    private static void writeVarInt(final ByteBuf data, int value) {
        while ((value & ~0x7f) != 0) {
            data.writeByte(value & 0x7f | 0x80);
            value >>>= 7;
        }
        data.writeByte(value);
    }

}
