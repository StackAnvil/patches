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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Atomic command and biome settings resolved against this connection's selected resource packs. It also carries each
 * biome's client {@code surface_opacity}, which native blends across biome borders like the water surface color.
 */
public record FogState(List<Layer> layers, Map<String, Layer> biomes, Map<String, Distance> defaults, Map<String, Float> waterOpacity) {

    public static final String CHANNEL = "viabedrock:fog";
    public static final int VERSION = 4;
    public static final int MAX_LAYERS = 16;
    public static final int MAX_SETTINGS = 16;
    public static final int MAX_BIOMES = 1024;
    public static final FogState EMPTY = new FogState(List.of(), Map.of(), Map.of(), Map.of());
    public static String namespaced(final String name) {
        return name.indexOf(':') < 0 ? "minecraft:" + name : name;
    }

    public FogState {
        layers = List.copyOf(layers);
        if (layers.size() > MAX_LAYERS || biomes.size() > MAX_BIOMES) {
            throw new IllegalArgumentException("Too many fog layers or biomes");
        }
        final Map<String, Layer> canonical = new LinkedHashMap<>();
        for (final Map.Entry<String, Layer> entry : biomes.entrySet()) {
            if (entry.getKey().isEmpty() || entry.getKey().length() > 256) {
                throw new IllegalArgumentException("Invalid fog biome");
            }
            if (canonical.put(namespaced(entry.getKey()), entry.getValue()) != null) {
                throw new IllegalArgumentException("Duplicate fog biome");
            }
        }
        biomes = Map.copyOf(canonical);
        defaults = immutableDistances(defaults);
        if (waterOpacity.size() > MAX_BIOMES) {
            throw new IllegalArgumentException("Too many water opacity biomes");
        }
        final Map<String, Float> opacity = new LinkedHashMap<>();
        for (final Map.Entry<String, Float> entry : waterOpacity.entrySet()) {
            final float value = entry.getValue();
            if (entry.getKey().isEmpty() || entry.getKey().length() > 256 || !(value >= 0 && value <= 1)) {
                throw new IllegalArgumentException("Invalid water opacity");
            }
            if (opacity.put(namespaced(entry.getKey()), value) != null) {
                throw new IllegalArgumentException("Duplicate water opacity biome");
            }
        }
        waterOpacity = Map.copyOf(opacity);
    }

    /** A state without per-biome water opacity, so every biome takes the native default. */
    public FogState(final List<Layer> layers, final Map<String, Layer> biomes, final Map<String, Distance> defaults) {
        this(layers, biomes, defaults, Map.of());
    }

    private static Map<String, Distance> immutableDistances(final Map<String, Distance> distances) {
        if (distances.size() > MAX_SETTINGS) {
            throw new IllegalArgumentException("Too many fog settings");
        }
        for (final String medium : distances.keySet()) {
            if (medium.isEmpty() || medium.length() > 64) {
                throw new IllegalArgumentException("Invalid fog medium");
            }
        }
        return Map.copyOf(distances);
    }

    public record Layer(String identifier, Map<String, Distance> distances) {
        public Layer {
            if (identifier == null || identifier.isEmpty() || identifier.length() > 256) {
                throw new IllegalArgumentException("Invalid fog layer");
            }
            distances = immutableDistances(distances);
        }
    }

    /**
     * A fog setting in blocks, or as a fraction of the render distance. Water settings may carry the timed
     * {@code transition_fog} that native clients blend from when the camera enters water.
     */
    public record Distance(float start, float end, int color, boolean renderRelative, Transition transition) {
        public Distance {
            if (!Float.isFinite(start) || !Float.isFinite(end) || end < 0 || start > end || (color & 0xFF000000) != 0
                    || (renderRelative ? start < -1 || end > 1 : start < 0)
                    || transition != null && transition.initial.transition != null) {
                throw new IllegalArgumentException("Invalid fog distance");
            }
        }

        public Distance(final float start, final float end, final int color, final boolean renderRelative) {
            this(start, end, color, renderRelative, null);
        }

        public float start(final float renderDistance) {
            return this.renderRelative ? this.start * renderDistance : this.start;
        }

        public float end(final float renderDistance) {
            return this.renderRelative ? this.end * renderDistance : this.end;
        }
    }

    /**
     * A {@code transition_fog} entry: the initial setting and its timing in seconds and fractions of the full setting.
     */
    public record Transition(Distance initial, float minPercent, float midSeconds, float midPercent, float maxSeconds) {
        public Transition {
            if (initial == null || !Float.isFinite(minPercent) || !Float.isFinite(midSeconds) || !Float.isFinite(midPercent)
                    || !Float.isFinite(maxSeconds)) {
                throw new IllegalArgumentException("Invalid fog transition");
            }
        }
    }

}
