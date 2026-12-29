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
package net.pistonmaster.stackanvil.environment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

public class WorldClocks {

    public interface Input<E extends Exception> {
        int unsignedInt() throws E;
        long unsignedLong() throws E;
        int signedInt() throws E;
        boolean flag() throws E;
        int period() throws E;
        String name() throws E;
    }

    private static String namespaced(String name) {
        return name.indexOf(':') < 0 ? "minecraft:" + name : name;
    }

    private static final int SYNC_STATE = 0;
    private static final int INITIALIZE_REGISTRY = 1;
    private static final int ADD_TIME_MARKERS = 2;
    private static final int REMOVE_TIME_MARKERS = 3;
    private static final int MAX_CLOCKS = 256;

    private final Map<Long, String> clockNames = new HashMap<>();
    private final Map<Long, ClockSample> clocks = new LinkedHashMap<>();
    private final Map<Long, Map<Long, TimeMarker>> markers = new LinkedHashMap<>();
    private LegacyClock legacyOverworld;
    private boolean daylightCycle = true;

    public void setLegacyTime(final long gameTime, final long time, final boolean running) {
        this.clocks.values().removeIf(clock -> namespaced(clock.wireUpdate().name()).equals("minecraft:overworld"));
        this.legacyOverworld = new LegacyClock(gameTime, time, running);
        this.daylightCycle = running;
    }

    public Optional<ClockUpdate> updateDayCycle(final long gameTime, final int clientTick, final boolean running) {
        if (this.legacyOverworld != null) {
            this.daylightCycle = running;
            if (this.legacyOverworld.running() == running) {
                return Optional.empty();
            }
            final long time = this.legacyOverworld.time() + (this.legacyOverworld.running()
                ? Math.max(0L, gameTime - this.legacyOverworld.gameTime()) : 0L);
            this.setLegacyTime(gameTime, time, running);
            return Optional.of(new ClockUpdate("minecraft:overworld", time, !running));
        }
        if (this.daylightCycle == running) {
            return Optional.empty();
        }
        ClockUpdate changed = null;
        for (Map.Entry<Long, ClockSample> entry : this.clocks.entrySet()) {
            final ClockSample sample = entry.getValue();
            if (namespaced(sample.wireUpdate().name()).equals("minecraft:overworld")) {
                final ClockUpdate current = this.project(sample, clientTick);
                changed = new ClockUpdate(sample.wireUpdate().name(), current.time(), sample.wireUpdate().paused());
                entry.setValue(new ClockSample(changed, clientTick));
            }
        }
        this.daylightCycle = running;
        return changed != null ? Optional.of(this.resolve(changed, 0L)) : Optional.empty();
    }

    public <E extends Exception> List<ClockUpdate> readUpdates(final Input<E> wrapper) throws E {
        return this.readUpdates(wrapper, 0);
    }

    public <E extends Exception> List<ClockUpdate> readUpdates(final Input<E> wrapper, final int clientTick) throws E {
        final int type = wrapper.unsignedInt();
        if (type == ADD_TIME_MARKERS || type == REMOVE_TIME_MARKERS) {
            final long id = wrapper.unsignedLong();
            final Map<Long, TimeMarker> markers = new LinkedHashMap<>(this.markers.getOrDefault(id, Map.of()));
            if (type == ADD_TIME_MARKERS) {
                markers.putAll(readMarkers(wrapper));
            } else {
                final int count = readCount(wrapper);
                for (int i = 0; i < count; i++) {
                    markers.remove(wrapper.unsignedLong());
                }
            }
            if (this.clockNames.containsKey(id)) {
                this.markers.put(id, markers);
            }
            return List.of();
        }
        if (type != INITIALIZE_REGISTRY && type != SYNC_STATE) {
            throw new IllegalArgumentException("Invalid world clock update type: " + type);
        }

        // A truncated registry or state list must not replace any part of the last usable sample.
        final int count = readCount(wrapper);
        final Map<Long, ClockSample> samples = new LinkedHashMap<>();
        final Map<Long, Map<Long, TimeMarker>> markers = new LinkedHashMap<>();
        final List<ClockUpdate> updates = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final long id = wrapper.unsignedLong();
            final String name = type == INITIALIZE_REGISTRY ? readName(wrapper) : this.clockNames.get(id);
            final int time = wrapper.signedInt();
            final boolean paused = wrapper.flag();
            if (type == INITIALIZE_REGISTRY) {
                markers.put(id, readMarkers(wrapper));
            }
            if (name != null) {
                final ClockUpdate update = new ClockUpdate(name, time, paused);
                samples.put(id, new ClockSample(update, clientTick));
                updates.add(this.resolve(update, 0L));
            }
        }
        if (type == INITIALIZE_REGISTRY) {
            this.clockNames.clear();
            samples.forEach((id, sample) -> this.clockNames.put(id, sample.wireUpdate().name()));
            this.clocks.clear();
            this.markers.clear();
            this.markers.putAll(markers);
        }
        this.clocks.putAll(samples);
        if (updates.stream().anyMatch(update -> namespaced(update.name()).equals("minecraft:overworld"))) {
            this.legacyOverworld = null;
        }
        return updates;
    }

    /** The current Overworld time, from a legacy SetTime value or the explicit minecraft:overworld clock. */
    public OptionalLong overworldTime(final long gameTime, final int clientTick) {
        if (this.legacyOverworld != null) {
            return OptionalLong.of(this.legacyOverworld.time() + (this.legacyOverworld.running()
                ? Math.max(0L, gameTime - this.legacyOverworld.gameTime()) : 0L));
        }
        for (ClockUpdate clock : this.currentClocks(clientTick)) {
            if (namespaced(clock.name()).equals("minecraft:overworld")) {
                return OptionalLong.of(clock.time());
            }
        }
        return OptionalLong.empty();
    }

    public List<ClockUpdate> currentClocks(final int clientTick) {
        return this.clocks.values().stream().map(sample -> this.project(sample, clientTick)).toList();
    }

    private ClockUpdate project(final ClockSample sample, final int clientTick) {
        return this.resolve(sample.wireUpdate(), Math.max(0L, (long) clientTick - sample.clientTick()));
    }

    private ClockUpdate resolve(final ClockUpdate update, final long elapsed) {
        // Native Overworld rendering also honors the game rule when the explicit wire clock is unpaused.
        final boolean paused = update.paused() || (!this.daylightCycle && namespaced(update.name()).equals("minecraft:overworld"));
        return new ClockUpdate(update.name(), update.time() + (paused ? 0L : elapsed), paused);
    }

    public List<String> markerNames() {
        return this.markers.values().stream().flatMap(markers -> markers.values().stream()).map(TimeMarker::name).distinct().toList();
    }

    private static <E extends Exception> Map<Long, TimeMarker> readMarkers(final Input<E> wrapper) throws E {
        final Map<Long, TimeMarker> markers = new LinkedHashMap<>();
        final int count = readCount(wrapper);
        for (int i = 0; i < count; i++) {
            final long id = wrapper.unsignedLong();
            final String name = readName(wrapper);
            final int time = wrapper.signedInt();
            final Integer period = wrapper.flag() ? wrapper.period() : null;
            markers.put(id, new TimeMarker(name, time, period));
        }
        return markers;
    }

    private static <E extends Exception> String readName(final Input<E> wrapper) throws E {
        final String name = wrapper.name();
        if (name.length() > 128) {
            throw new IllegalArgumentException("World clock or marker name exceeds 128 characters");
        }
        return name;
    }

    private static <E extends Exception> int readCount(final Input<E> wrapper) throws E {
        final int count = wrapper.unsignedInt();
        if (count < 0 || count > MAX_CLOCKS) {
            throw new IllegalArgumentException("Too many world clocks or time markers: " + count);
        }
        return count;
    }

    private record TimeMarker(String name, int time, Integer period) {
    }

    public record ClockUpdate(String name, long time, boolean paused) {
    }

    private record ClockSample(ClockUpdate wireUpdate, int clientTick) {
    }

    private record LegacyClock(long gameTime, long time, boolean running) {
    }

}
