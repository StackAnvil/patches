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

package net.pistonmaster.stackanvil.jsonui;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;

/** Aseprite tracks retain phase across resets and select frames by elapsed milliseconds. */
public final class NativeUiAseprite {
    private float elapsed;

    public Frame advance(final Metadata metadata, final float delta) {
        if (metadata == null) return null;
        this.elapsed += delta;
        if (metadata.duration == 0) return new Frame(0, 0, 0);
        final float milliseconds = this.elapsed * 1000;
        // CVTTSS2SI returns the minimum integer for a float outside the signed range.
        final int time = milliseconds >= 2147483648F || milliseconds < -2147483648F ? Integer.MIN_VALUE : (int) milliseconds;
        int position = time % metadata.duration;
        for (final Frame frame : metadata.frames) {
            position -= frame.duration;
            if (position < 0) return frame;
        }
        return new Frame(0, 0, 0);
    }

    public record Frame(int x, int y, int duration) {}

    public record Metadata(float width, float height, List<Frame> frames, int duration) {
        public static Metadata parse(final JsonElement value) {
            if (value == null || value.isJsonNull()) return null;
            final var object = value.getAsJsonObject();
            final var size = object.getAsJsonArray("size");
            if (size.size() != 2) throw new IllegalArgumentException("Invalid native atlas size");
            final float width = size.get(0).getAsFloat(), height = size.get(1).getAsFloat();
            if (!Float.isFinite(width) || !Float.isFinite(height)) throw new IllegalArgumentException("Non-finite native atlas size");
            final var frames = new ArrayList<Frame>();
            int duration = 0;
            for (final var item : object.getAsJsonArray("frames")) {
                final var fields = item.getAsJsonArray();
                if (fields.size() != 3) throw new IllegalArgumentException("Invalid native atlas frame");
                final var frame = new Frame(fields.get(0).getAsInt(), fields.get(1).getAsInt(), fields.get(2).getAsInt());
                if (frame.x < 0 || frame.y < 0 || frame.duration <= 0) throw new IllegalArgumentException("Invalid native atlas frame");
                frames.add(frame);
                duration += frame.duration;
            }
            return new Metadata(width, height, List.copyOf(frames), duration);
        }
    }
}
