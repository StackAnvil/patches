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

package net.pistonmaster.stackanvil.audio;

import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Decodes the bundled Opus sound container. The bundler re-encodes the native FSB5 banks with
 * libopus at 64 kbps after it resamples them to an Opus rate. Positions in the header already use
 * that rate. Each packet holds 20 ms.
 *
 * <p>Layout, little-endian: {@code SAOP}, version 1, channels (u8), pre-skip (u16), sample rate,
 * frames, loop start, exclusive loop end (0 without a loop), packet count (u32 each), one u16
 * size per packet, then the packets.
 */
final class BedrockOpusSound {
    static final int MAGIC = 0x504F4153;
    private static final int HEADER_BYTES = 28;
    private static final int MAX_PACKET_BYTES = 1275;

    private BedrockOpusSound() {}

    static BedrockAudio read(final ByteBuffer data) throws IOException {
        final byte[] bytes = data.array();
        if (bytes.length < HEADER_BYTES)
            throw new IOException("Truncated Bedrock Opus sound");
        final int channels = Byte.toUnsignedInt(data.get(5));
        final int preSkip = Short.toUnsignedInt(data.getShort(6));
        final int rate = data.getInt(8), samples = data.getInt(12);
        final int loopStart = data.getInt(16), loopEnd = data.getInt(20), packets = data.getInt(24);
        if (data.get(4) != 1)
            throw new IOException("Unsupported Bedrock Opus sound header");
        if (channels < 1 || channels > 2 || rate != 8000 && rate != 12000 && rate != 16000
                && rate != 24000 && rate != 48000)
            throw new IOException("Unsupported Bedrock Opus sound format");
        final int frame = rate / 50;
        // Check every dimension before allocating: the PCM size, then the exact packet count
        // that covers the pre-skip and the frames, then the packet table against the file size.
        if (samples <= 0 || (long) samples * channels * 2 > BedrockAudio.MAX_PCM_BYTES
                || preSkip >= frame || packets != (int) (((long) preSkip + samples + frame - 1) / frame)
                || (long) HEADER_BYTES + (long) packets * 2 > bytes.length)
            throw new IOException("Invalid Bedrock Opus sound dimensions");
        if (loopStart != 0 || loopEnd != 0) {
            if (loopStart < 0 || loopEnd <= loopStart || loopEnd > samples)
                throw new IOException("Invalid Bedrock Opus sound loop range");
        }
        long payload = 0;
        for (int index = 0; index < packets; index++) {
            final int size = Short.toUnsignedInt(data.getShort(HEADER_BYTES + index * 2));
            if (size == 0 || size > MAX_PACKET_BYTES) throw new IOException("Invalid Bedrock Opus packet size");
            payload += size;
        }
        if (HEADER_BYTES + (long) packets * 2 + payload != bytes.length)
            throw new IOException("Invalid Bedrock Opus sound length");
        final byte[] pcm = new byte[samples * channels * 2];
        final ByteBuffer output = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
        final short[] decoded = new short[frame * channels];
        try {
            final OpusDecoder decoder = new OpusDecoder(rate, channels);
            int cursor = HEADER_BYTES + packets * 2;
            // Position of the decoder output relative to the first kept frame.
            int position = -preSkip;
            for (int index = 0; index < packets; index++) {
                final int size = Short.toUnsignedInt(data.getShort(HEADER_BYTES + index * 2));
                if (decoder.decode(bytes, cursor, size, decoded, 0, frame, false) != frame)
                    throw new IOException("Invalid Bedrock Opus packet duration");
                cursor += size;
                final int first = Math.max(0, -position), last = Math.min(frame, samples - position);
                for (int sample = first; sample < last; sample++)
                    for (int channel = 0; channel < channels; channel++)
                        output.putShort(((position + sample) * channels + channel) * 2, decoded[sample * channels + channel]);
                position += frame;
            }
        } catch (OpusException | RuntimeException invalid) {
            throw new IOException("Invalid Bedrock Opus sound", invalid);
        }
        return new BedrockAudio(pcm, rate, channels, samples, loopStart, loopEnd);
    }
}
