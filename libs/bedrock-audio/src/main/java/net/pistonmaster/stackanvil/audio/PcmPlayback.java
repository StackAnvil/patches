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

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayDeque;

/** Repeats whole PCM frames without duplicating the sample, and tracks queued OpenAL frames. */
public class PcmPlayback implements AutoCloseable {
    private final byte[] pcm;
    private final AudioFormat format;
    private final int frameCount;
    private final int loops;
    private final long end;
    private final ArrayDeque<Integer> queued = new ArrayDeque<>();
    private long cursor, processed;
    private boolean closed;

    public PcmPlayback(final byte[] pcm, final AudioFormat format, final int loops, final float offset) {
        if (pcm.length == 0 || pcm.length % format.getFrameSize() != 0 || loops < -1
                || !Float.isFinite(offset) || offset < 0) throw new IllegalArgumentException("Invalid sound playback bounds");
        this.pcm = pcm;
        this.format = format;
        this.frameCount = pcm.length / format.getFrameSize();
        this.loops = loops;
        this.end = loops == -1 ? Long.MAX_VALUE : (loops + 1L) * this.frameCount;
        this.cursor = this.processed = Math.min(this.frameCount, (long) (offset * format.getSampleRate()));
    }

    /** A server seek supplies whole milliseconds. Convert directly to frames to avoid rounding twice. */
    protected PcmPlayback(final byte[] pcm, final AudioFormat format, final int loops, final Duration offset) {
        this(pcm, format, loops, 0F);
        if (offset.isNegative()) throw new IllegalArgumentException("Invalid sound playback bounds");
        final long frames = (long) (offset.toMillis() * (double) format.getSampleRate() / 1000D);
        this.cursor = this.processed = Math.min(this.frameCount, frames);
    }

    /** Advance an explicitly scheduled sound before the first OpenAL buffer is filled. */
    public void catchUp(final double seconds) {
        final long frames = (long) (seconds * this.format.getSampleRate());
        this.cursor += Math.clamp(frames, 0L, this.end - this.cursor);
        this.processed = this.cursor;
    }

    public boolean finished() {
        return this.cursor == this.end;
    }

    public AudioFormat getFormat() { return this.format; }

    public ByteBuffer read(final int requested) {
        if (requested < 0) throw new IllegalArgumentException("Negative PCM buffer size");
        final int frames = this.closed ? 0 : (int) Math.min(requested / this.format.getFrameSize(), this.end - this.cursor);
        if (frames == 0) return null;
        final ByteBuffer bytes = ByteBuffer.allocateDirect(frames * this.format.getFrameSize());
        int remaining = frames;
        while (remaining > 0) {
            final int start = (int) (this.cursor % this.frameCount);
            final int count = Math.min(remaining, this.frameCount - start);
            bytes.put(this.pcm, start * this.format.getFrameSize(), count * this.format.getFrameSize());
            this.cursor += count;
            remaining -= count;
        }
        if (frames > 0) this.queued.addLast(frames);
        return bytes.flip();
    }

    /** Called on the sound executor after Channel removes processed OpenAL buffers. */
    public void processed(final int count) {
        for (int index = 0; index < count; index++) {
            final Integer frames = this.queued.pollFirst();
            if (frames == null) throw new IllegalStateException("Unexpected processed PCM buffer");
            this.processed += frames;
        }
    }

    public int remainingLoops(final int sampleOffset) {
        return this.loops == -1 ? -1 : (int) Math.max(0, this.loops - (this.processed + Math.max(0, sampleOffset)) / this.frameCount);
    }

    @Override public void close() { this.closed = true; }
}
