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
package net.pistonmaster.stackanvil.replay;

import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Bounded seek points for a replay and the host's matching world or physics snapshots. */
public final class ReplayCheckpoints<S> {
    private record Point<S>(ReplayTimeline.Checkpoint timeline, S state) {}
    private final ReplayTimeline timeline;
    private final NavigableMap<Long, Point<S>> points = new TreeMap<>();
    private final int limit;

    public ReplayCheckpoints(ReplayTimeline timeline, int limit) {
        if (limit < 1) throw new IllegalArgumentException("Checkpoint limit must be positive");
        this.timeline = timeline;
        this.limit = limit;
    }

    /** Save an immutable host snapshot after advancing to the given scene time. */
    public void save(long sceneNanos, long now, S snapshot) {
        points.put(sceneNanos, new Point<>(timeline.checkpoint(now), snapshot));
        while (points.size() > limit) points.pollFirstEntry();
    }

    /** Restore the nearest earlier point. Return its scene time so the host can simulate the remaining interval. */
    public long seek(long sceneNanos, long now, Consumer<S> restore) {
        var entry = points.floorEntry(sceneNanos);
        if (entry == null) throw new IllegalArgumentException("No retained checkpoint before target");
        restore.accept(entry.getValue().state());
        timeline.restore(entry.getValue().timeline(), now);
        return entry.getKey();
    }
}
