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

package net.pistonmaster.stackanvil.emotes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;

/** Per-player world playback. GUI previews can observe the current track without setting its origin. */
public final class EmotePlayback<A, P> {
    private final Map<UUID, Track<A, P>> tracks = new HashMap<>();
    private final Predicate<A> stopped;
    private final ToDoubleBiFunction<P, P> distanceSquared;

    public EmotePlayback(Predicate<A> stopped, ToDoubleBiFunction<P, P> distanceSquared) {
        this.stopped = stopped;
        this.distanceSquared = distanceSquared;
    }

    public void start(UUID player, UUID emote, A animation, long received, long ticks, long now) {
        final float duration = ticks > 0 ? ticks / 20F : Float.POSITIVE_INFINITY;
        final var track = new Track<A, P>(emote, animation, received, duration, null);
        if (!expired(track, now)) tracks.put(player, track);
    }

    public Track<A, P> current(UUID player, long now) {
        final var track = tracks.get(player);
        return track == null || expired(track, now) ? null : track;
    }

    public Track<A, P> sample(UUID player, P position, long now) {
        var track = current(player, now);
        if (track == null || track.origin() != null && distanceSquared.applyAsDouble(track.origin(), position) > 0.0004) {
            tracks.remove(player);
            return null;
        }
        if (track.origin() == null) {
            track = new Track<>(track.id(), track.animation(), track.started(), track.duration(), position);
            tracks.put(player, track);
        }
        return track;
    }

    private boolean expired(Track<A, P> track, long now) {
        return stopped.test(track.animation()) || (now - track.started()) / 1_000_000_000D >= track.duration();
    }

    public void tick(long now) {
        tracks.values().removeIf(track -> expired(track, now));
    }

    public void remove(UUID player) {
        tracks.remove(player);
    }

    public void clear() {
        tracks.clear();
    }

    public record Track<A, P>(UUID id, A animation, long started, float duration, P origin) {
        public float seconds(long now) {
            return (now - started) / 1_000_000_000F;
        }
    }
}
