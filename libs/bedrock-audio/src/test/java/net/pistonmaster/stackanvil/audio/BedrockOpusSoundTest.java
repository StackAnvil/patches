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

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

final class BedrockOpusSoundTest {
    /**
     * The bundler encoded a 44.1 kHz stereo PCM16 bank of 4,410 frames, with 441 Hz and 882 Hz
     * sines and a loop over frames 441 to 3969. Opus moves it to 48 kHz.
     */
    private static byte[] fixture() throws IOException {
        try (final var input = BedrockOpusSoundTest.class.getResourceAsStream("/opus/sine-44k-stereo.saop")) {
            return input.readAllBytes();
        }
    }

    @Test
    void rejectsUnknownContainersEvenWithValidOpusPackets() throws IOException {
        final byte[] invalid = fixture();
        invalid[0] = 0;
        assertThrows(IOException.class, () -> BedrockAudio.decode(invalid));
    }

    @Test
    void keepsTheScaledLengthLoopAndWaveformOfTheSourceBank() throws Exception {
        final var audio = BedrockAudio.decode(fixture());
        assertEquals(48000, audio.sampleRate());
        assertEquals(2, audio.channels());
        assertEquals(4800, audio.samples());
        assertEquals(4800 * 2 * 2, audio.pcm().length);
        assertEquals(480, audio.loopStart());
        assertEquals(4320, audio.loopEnd());
        final ByteBuffer pcm = ByteBuffer.wrap(audio.pcm()).order(ByteOrder.LITTLE_ENDIAN);
        // Opus is lossy, so compare away from the edges against the source sines at 48 kHz.
        double signal = 0, left = 0, right = 0;
        for (int frame = 480; frame < 4320; frame++) {
            final double first = 16000 * Math.sin(2 * Math.PI * 441 * frame / 48000.0);
            final double second = 8000 * Math.sin(2 * Math.PI * 882 * frame / 48000.0);
            signal += first * first;
            left += Math.pow(first - pcm.getShort(frame * 4), 2);
            right += Math.pow(second - pcm.getShort(frame * 4 + 2), 2) * 4;
        }
        assertTrue(10 * Math.log10(signal / left) > 25, "left channel signal-to-noise ratio");
        assertTrue(10 * Math.log10(signal / right) > 25, "right channel signal-to-noise ratio");
    }

    @Test
    void rejectsTruncatedOrInconsistentContainersBeforeAllocatingPcm() throws Exception {
        final byte[] bytes = fixture();
        for (final int length : new int[] {0, 4, 27, 28, 100, bytes.length - 1})
            assertThrows(IOException.class, () -> BedrockAudio.decode(Arrays.copyOf(bytes, length)));
        assertThrows(IOException.class, () -> BedrockAudio.decode(Arrays.copyOf(bytes, bytes.length + 1)));
        // Version, channels, pre-skip, rate, an oversized frame count, loop and packet count.
        final int[][] fields = {{4, 2}, {5, 3}, {6, 960}, {8, 44100}, {12, Integer.MAX_VALUE},
                {12, 5800}, {16, 4320}, {20, 4801}, {24, 7}};
        for (final int[] field : fields) {
            final byte[] invalid = bytes.clone();
            final ByteBuffer data = ByteBuffer.wrap(invalid).order(ByteOrder.LITTLE_ENDIAN);
            if (field[0] == 4 || field[0] == 5) data.put(field[0], (byte) field[1]);
            else if (field[0] == 6) data.putShort(field[0], (short) field[1]);
            else data.putInt(field[0], field[1]);
            assertThrows(IOException.class, () -> BedrockAudio.decode(invalid), "field " + field[0]);
        }
        final byte[] emptyPacket = bytes.clone();
        ByteBuffer.wrap(emptyPacket).order(ByteOrder.LITTLE_ENDIAN).putShort(28, (short) 0);
        assertThrows(IOException.class, () -> BedrockAudio.decode(emptyPacket));
    }

    @Test
    void rejectsPacketsThatDoNotDecodeToOneFrame() throws Exception {
        final byte[] bytes = fixture();
        final int packets = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(24);
        // The first packet's TOC byte selects the CELT 2.5 ms configuration instead of 20 ms.
        final byte[] shortFrame = bytes.clone();
        shortFrame[28 + packets * 2] = (byte) ((16 << 3) | (shortFrame[28 + packets * 2] & 7));
        assertThrows(IOException.class, () -> BedrockAudio.decode(shortFrame));
    }
}
