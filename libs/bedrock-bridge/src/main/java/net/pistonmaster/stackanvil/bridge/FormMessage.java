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

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

/** One complete native form payload. The host supplies its negotiated protocol. */
public record FormMessage(Channel channel, int context, int formId, String form) {
    public enum Channel { NATIVE, SERVER_SETTINGS }

    public FormMessage(int context, int formId, String form) {
        this(Channel.NATIVE, context, formId, form);
    }

    public static final String CHANNEL = "viabedrock:native_form_inputs_v1";
    public static final String SETTINGS_CHANNEL = "viabedrock:server_settings_v1";
    public static final int MAX_PAYLOAD_BYTES = 1 << 20;
    private static final int FORMAT = 1;

    public FormMessage {
        if (channel == null || context < (channel == Channel.NATIVE ? 1 : 0) || form == null || form.length() > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid native form");
        }
    }

    public byte[] encode(int protocol) {
        final byte[] bytes = form.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_PAYLOAD_BYTES) throw new IllegalArgumentException("Native form exceeds the payload limit");
        final var out = new ByteArrayOutputStream(bytes.length + 25);
        for (int value : new int[]{FORMAT, protocol, context, formId, bytes.length}) {
            while ((value & ~127) != 0) {
                out.write(value & 127 | 128);
                value >>>= 7;
            }
            out.write(value);
        }
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    public static FormMessage decode(int protocol, ByteBuffer buffer) {
        return decode(Channel.NATIVE, protocol, buffer);
    }

    public static FormMessage decode(Channel channel, int protocol, ByteBuffer buffer) {
        if (buffer.remaining() > MAX_PAYLOAD_BYTES + 32 || read(buffer) != FORMAT || read(buffer) != protocol) {
            throw new IllegalArgumentException("Unsupported native form message");
        }
        final int context = read(buffer);
        final int id = read(buffer);
        final int length = read(buffer);
        if (length < 0 || length > MAX_PAYLOAD_BYTES || length != buffer.remaining()) {
            throw new IllegalArgumentException("Invalid native form length");
        }
        try {
            return new FormMessage(channel, context, id, StandardCharsets.UTF_8.newDecoder().decode(buffer).toString());
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Invalid native form UTF-8", e);
        }
    }

    private static int read(ByteBuffer buffer) {
        int value = 0;
        for (int shift = 0; shift < 32 && buffer.hasRemaining(); shift += 7) {
            final int part = buffer.get() & 255;
            if (shift == 28 && (part & 0xF0) != 0) break;
            value |= (part & 127) << shift;
            if (part < 128) return value;
        }
        throw new IllegalArgumentException("Invalid native form VarInt");
    }
}
