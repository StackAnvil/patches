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

package net.pistonmaster.stackanvil.environment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Resolves a medium through the native weighted fog stack: commands, camera biome samples, then data defaults. */
public final class FogStack {
    /**
     * Native 1.26.60.5 biome sample offsets from the floored camera position (table 0x14f246c50):
     * the center, 12 blocks along each horizontal axis and 8 blocks along each diagonal, at dy 0, -3 and +3.
     */
    public static final int[][] BIOME_SAMPLES = {
        {0, 0, 0}, {-12, 0, 0}, {-8, 0, -8}, {0, 0, -12}, {8, 0, -8}, {12, 0, 0}, {8, 0, 8}, {0, 0, 12}, {-8, 0, 8},
        {0, -3, 0}, {-12, -3, 0}, {-8, -3, -8}, {0, -3, -12}, {8, -3, -8}, {12, -3, 0}, {8, -3, 8}, {0, -3, 12}, {-8, -3, 8},
        {0, 3, 0}, {-12, 3, 0}, {-8, 3, -8}, {0, 3, -12}, {8, 3, -8}, {12, 3, 0}, {8, 3, 8}, {0, 3, 12}, {-8, 3, 8}
    };

    private FogStack() {
    }

    /**
     * Native FogManager::calculateCurrentDistanceSetting (0x142148a80) walks the layers from the top. Each layer adds
     * the remaining weight times the sum of its defined samples divided by its sample count, then keeps the weight of
     * its undefined samples for the layers below. A command layer holds one sample, so the topmost command that
     * defines the medium takes all weight. The biome layer holds one sample per biome position. The data default
     * comes last (fallback lambda 0x1421c9ad0) and any weight left after it adds black at distance 0.
     *
     * @param biomes the biome key at each sample position, or null where none is known
     * @param distance the native fog distance that scales render-relative settings
     * @return the blended setting in blocks, or null if no layer defines the medium
     */
    public static FogSetting resolve(final FogState state, final String medium, final List<String> biomes,
                                        final float distance) {
        final float[] mixed = walk(state, medium, biomes, false, distance);
        return mixed == null ? null : setting(mixed);
    }

    /**
     * Native resolves the water transition through the same weighted walk (0x142149e30). A setting without
     * {@code transition_fog} counts as undefined, and the remaining weight adds a zeroed transition (0x152945780,
     * copied from the zeroed setting by 0x1421ccd30): black initial fog at distance 0 that ends after 0 seconds.
     *
     * @return the blended transition in blocks, which ends at once when no layer defines one
     */
    public static FogTransition resolveTransition(final FogState state, final String medium, final List<String> biomes,
                                           final float distance) {
        final float[] mixed = walk(state, medium, biomes, true, distance);
        if (mixed == null) return FogTransition.NONE;
        return new FogTransition(setting(mixed), mixed[5], mixed[6], mixed[7], mixed[8]);
    }

    /** Mixes color, start and end, and for transitions also min_percent, mid_seconds, mid_percent and max_seconds. */
    private static float [] walk(final FogState state, final String medium, final List<String> biomes,
                                           final boolean transitions, final float distance) {
        final List<List<FogState.Distance>> layers = new ArrayList<>();
        for (int i = state.layers().size() - 1; i >= 0; i--) {
            layers.add(Collections.singletonList(state.layers().get(i).distances().get(medium)));
        }
        final List<FogState.Distance> samples = new ArrayList<>(biomes.size());
        for (final String biome : biomes) {
            final FogState.Layer layer = biome == null ? null : state.biomes().get(FogState.namespaced(biome));
            samples.add(layer == null ? null : layer.distances().get(medium));
        }
        layers.add(samples);
        layers.add(Collections.singletonList(state.defaults().get(medium)));

        float weight = 1F;
        final float[] mixed = new float[9];
        for (final var layer : layers) {
            if (layer.isEmpty()) continue;
            int defined = 0;
            final float[] sum = new float[mixed.length];
            for (final FogState.Distance sample : layer) {
                if (sample == null || transitions && sample.transition() == null) continue;
                defined++;
                add(sum, sample, transitions, distance);
            }
            final float share = weight / layer.size();
            for (int i = 0; i < mixed.length; i++) {
                mixed[i] += sum[i] * share;
            }
            if (defined == layer.size()) return mixed;
            weight *= 1F - (float) defined / layer.size();
        }
        // Native would resolve black fog at distance 0 here. No defined layer usually means the world's fog data has
        // not arrived, so keep Java fog instead.
        if (weight >= 1F) return null;
        // Native fills the rest with a zeroed setting: black, start and end 0 (0x152945670, set by 0x1421ccd30).
        return mixed;
    }

    private static void add(final float[] sum, final FogState.Distance sample, final boolean transitions, final float distance) {
        final FogState.Transition transition = transitions ? sample.transition() : null;
        final FogState.Distance setting = transition == null ? sample : transition.initial();
        sum[0] += (setting.color() >> 16 & 255) / 255F;
        sum[1] += (setting.color() >> 8 & 255) / 255F;
        sum[2] += (setting.color() & 255) / 255F;
        sum[3] += setting.start(distance);
        sum[4] += setting.end(distance);
        if (transition != null) {
            sum[5] += transition.minPercent();
            sum[6] += transition.midSeconds();
            sum[7] += transition.midPercent();
            sum[8] += transition.maxSeconds();
        }
    }

    private static FogSetting setting(final float[] mixed) {
        return new FogSetting(mixed[0], mixed[1], mixed[2], mixed[3], mixed[4]);
    }
}
