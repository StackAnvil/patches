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
package net.pistonmaster.stackanvil.audio;

import java.util.ArrayDeque;
import java.util.List;

/**
 * Bedrock custom music, as sent by the /music command and the script music API.
 * <p>
 * The server sends LevelEventGenericPacket events 1900 to 1903. The client keeps a queue whose front entry is the
 * current track. {@link Queue} reproduces that queue; the client integration plays its effects on the music channel.
 */
public final class Music {

    /** The client accepts a stop fade of at most ten seconds. */
    public static final float MAX_STOP_FADE_SECONDS = 10F;

    private Music() {
    }

    public enum Action {
        QUEUE, PLAY, STOP, SET_VOLUME
    }

    public record Track(String name, float volume, float fadeSeconds, boolean loop) {
    }

    /**
     * One custom music event. {@code track} is present for queue and play, {@code fadeSeconds} for stop and
     * {@code volume} for set volume.
     */
    public record Command(Action action, Track track, float fadeSeconds, float volume) {

    }

    /** Something the music channel must do after a queue change. */
    public sealed interface Effect permits Start, FadeOut, SetVolume {
    }

    /** Start {@code track} after {@code delaySeconds}. */
    public record Start(Track track, float delaySeconds) implements Effect {
    }

    /** Fade the playing music to silence over {@code seconds}, then stop it. */
    public record FadeOut(float seconds) implements Effect {
    }

    /** Set the volume of the playing custom track. */
    public record SetVolume(float volume) implements Effect {
    }

    /** The client's custom music queue. Its first entry is the current track. */
    public static final class Queue {

        private final ArrayDeque<Track> tracks = new ArrayDeque<>();

        /**
         * Applies a command.
         *
         * @param musicPlaying whether any music, custom or ambient, is audible now
         * @return the effects to apply, in order
         */
        public List<Effect> accept(final Command command, final boolean musicPlaying) {
            return switch (command.action()) {
                case QUEUE -> this.queue(command.track(), musicPlaying);
                case PLAY -> {
                    this.tracks.clear();
                    this.tracks.add(command.track());
                    final Start start = new Start(command.track(), 0F);
                    yield musicPlaying ? List.of(new FadeOut(command.track().fadeSeconds()), start) : List.of(start);
                }
                case STOP -> {
                    this.tracks.clear();
                    yield List.of(new FadeOut(Math.clamp(command.fadeSeconds(), 0F, MAX_STOP_FADE_SECONDS)));
                }
                case SET_VOLUME -> List.of(new SetVolume(command.volume()));
            };
        }

        /** Called when the current track ends by itself. A looping track never ends. */
        public List<Effect> finished() {
            final Track current = this.tracks.peekFirst();
            if (current == null) {
                return List.of();
            }
            if (current.loop()) {
                return List.of(new Start(current, 0F));
            }
            this.tracks.removeFirst();
            final Track next = this.tracks.peekFirst();
            return next == null ? List.of() : List.of(new Start(next, next.fadeSeconds()));
        }

        /** Whether custom music owns the music channel. Ambient music must not start while this is true. */
        public boolean active() {
            return !this.tracks.isEmpty();
        }

        public int size() {
            return this.tracks.size();
        }

        public Track current() {
            return this.tracks.peekFirst();
        }

        public void clear() {
            this.tracks.clear();
        }

        private List<Effect> queue(final Track track, final boolean musicPlaying) {
            if (this.tracks.isEmpty()) {
                this.tracks.add(track);
                if (!musicPlaying) {
                    return List.of(new Start(track, 0F));
                }
                return List.of(new FadeOut(track.fadeSeconds()), new Start(track, track.fadeSeconds()));
            }
            // The client refuses to queue after a looping entry, because that entry never finishes.
            if (this.tracks.peekLast().loop()) {
                return List.of();
            }
            this.tracks.add(track);
            return List.of();
        }

    }

}
