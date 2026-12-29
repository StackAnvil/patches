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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Interleaved signed 16-bit little-endian PCM. The caller owns the sample array.
 * Sample count and loop positions use frames per channel. The loop end is exclusive,
 * or zero when there is no loop.
 */
public record BedrockAudio(byte[] pcm, int sampleRate, int channels, int samples, int loopStart, int loopEnd) {
    private static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    public static final int MAX_PCM_BYTES = 64 * 1024 * 1024;

    /** Decode a single-stream FSB5 bank or a StackAnvil Opus bundle by its header. */
    public static BedrockAudio decode(final byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < Integer.BYTES || bytes.length > MAX_FILE_BYTES)
            throw new IOException("Missing or oversized Bedrock sound file");
        final ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        return switch (data.getInt(0)) {
            case BedrockSoundBank.MAGIC -> BedrockSoundBank.read(data);
            case BedrockOpusSound.MAGIC -> BedrockOpusSound.read(data);
            default -> throw new IOException("Unsupported Bedrock sound file format");
        };
    }
}
