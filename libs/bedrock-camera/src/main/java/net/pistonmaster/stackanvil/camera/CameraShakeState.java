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
package net.pistonmaster.stackanvil.camera;

import java.util.List;
import java.util.Objects;

/** A sequenced command and a resumable snapshot of the native shake queues. */
public record CameraShakeState(long sequence, float elapsed, Snapshot snapshot, Command command) {

    public static final String CHANNEL = "viabedrock:camera_shake";
    public static final int MAX_EVENTS = 8192;
    public CameraShakeState {
        if (sequence < 0 || !Float.isFinite(elapsed) || elapsed < 0) {
            throw new IllegalArgumentException("Invalid camera shake timing");
        }
        Objects.requireNonNull(snapshot);
    }

    private static void validate(final int type, final float intensity, final float duration) {
        if (type < 0
                || type > 1
                || !Float.isFinite(intensity)
                || intensity <= 0
                || !Float.isFinite(duration)
                || duration <= 0) {
            throw new IllegalArgumentException("Invalid camera shake event");
        }
    }

    public record Snapshot(
            long seed, float phase, float positional, float rotational, List<Event> events) {
        public static final Snapshot EMPTY = new Snapshot(0, 0, 0, 0, List.of());

        public Snapshot {
            events = List.copyOf(events);
            if (!Float.isFinite(phase)
                    || phase < 0
                    || !Float.isFinite(positional)
                    || positional < 0
                    || positional > 4
                    || !Float.isFinite(rotational)
                    || rotational < 0
                    || rotational > 4
                    || events.size() > MAX_EVENTS) {
                throw new IllegalArgumentException("Invalid camera shake snapshot");
            }
        }
    }

    public record Event(int type, float intensity, float remaining) {
        public Event {
            validate(type, intensity, remaining);
        }
    }

    public record Command(boolean stop, int type, float intensity, float duration) {
        public Command {
            if (!stop) {
                validate(type, intensity, duration);
            }
        }
    }

}
