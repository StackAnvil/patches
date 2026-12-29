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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FogStackTest {
    private static final FogState.Distance RED = new FogState.Distance(0, 32, 0xFF0000, false);
    private static final FogState.Distance GREEN = new FogState.Distance(0, 96, 0x00FF00, false);
    private static final FogState.Layer RED_BIOME = new FogState.Layer("test:red", Map.of("air", RED));

    @Test
    void biomeSamplesWithoutAirFogPassTheirShareToTheDataDefault() {
        final var state = new FogState(List.of(), Map.of("minecraft:the_end", RED_BIOME), Map.of("air", GREEN));
        // 9 of the 27 samples near a biome boundary fall in the red End biome.
        final List<String> samples = new ArrayList<>();
        for (int i = 0; i < FogStack.BIOME_SAMPLES.length; i++) {
            samples.add(i % 3 == 0 ? "minecraft:the_end" : i % 3 == 1 ? "minecraft:plains" : null);
        }
        final FogSetting setting = FogStack.resolve(state, "air", samples, 176);
        assertNotNull(setting);
        assertEquals(1F / 3F, setting.red(), 0.00001F);
        assertEquals(2F / 3F, setting.green(), 0.00001F);
        assertEquals(0F, setting.blue());
        assertEquals(32F / 3F + 64F, setting.end(), 0.0001F);
    }

    @Test
    void partialBiomeCoverageWithoutDataDefaultFadesToBlackAtDistanceZero() {
        final var state = new FogState(List.of(), Map.of("minecraft:the_end", RED_BIOME), Map.of());
        final List<String> samples = new ArrayList<>();
        for (int i = 0; i < FogStack.BIOME_SAMPLES.length; i++) {
            samples.add(i % 3 == 0 ? "minecraft:the_end" : "minecraft:plains");
        }
        // The undefined two thirds take native's zeroed setting instead of repeating the red End fog.
        assertEquals(new FogSetting(1F / 3F, 0, 0, 0, 32F / 3F), FogStack.resolve(state, "air", samples, 176));
    }

    @Test
    void waterTransitionsWeighSamplesWithoutPassingSettingsThatLackOne() {
        // Vanilla cold ocean water fog, with its transition_fog.
        final var ocean = new FogState.Distance(0, 60, 0x14559B, false, new FogState.Transition(
            new FogState.Distance(0, 0.01F, 0x14559B, false), 0.25F, 5, 0.6F, 30));
        final var plain = new FogState.Distance(0, 60, 0x44AFF5, false);
        final var state = new FogState(List.of(new FogState.Layer("test:no_transition", Map.of("water", plain))),
            Map.of("minecraft:cold_ocean", new FogState.Layer("test:ocean", Map.of("water", ocean))), Map.of("water", plain));
        final List<String> samples = new ArrayList<>();
        for (int i = 0; i < FogStack.BIOME_SAMPLES.length; i++) {
            samples.add(i % 3 == 0 ? "minecraft:cold_ocean" : "minecraft:plains");
        }
        // The command defines water fog but no transition, so a third of the transition weight reaches the ocean
        // samples and the rest takes the zeroed default.
        final var transition = FogStack.resolveTransition(state, "water", samples, 176);
        assertEquals(10F, transition.maxSeconds(), 0.0001F);
        assertEquals(5F / 3F, transition.midSeconds(), 0.0001F);
        assertEquals(0.2F, transition.midPercent(), 0.0001F);
        assertEquals(0.25F / 3F, transition.minPercent(), 0.0001F);
        assertEquals(0.01F / 3F, transition.initial().end(), 0.000001F);
        assertEquals(0x9B / 255F / 3F, transition.initial().blue(), 0.000001F);
        // The command still takes all distance weight.
        assertEquals(new FogSetting(0x44 / 255F, 0xAF / 255F, 0xF5 / 255F, 0, 60), FogStack.resolve(state, "water", samples, 176));
        assertSame(FogTransition.NONE, FogStack.resolveTransition(state, "lava", samples, 176));
    }

    @Test
    void topmostCommandDefiningTheMediumReplacesBiomesAndDefaults() {
        final var blue = new FogState.Distance(8, 16, 0x0000FF, false);
        final var state = new FogState(List.of(
            new FogState.Layer("test:blue", Map.of("air", blue)),
            new FogState.Layer("test:water_only", Map.of("water", GREEN))
        ), Map.of("minecraft:the_end", RED_BIOME), Map.of("air", GREEN));
        assertEquals(new FogSetting(0, 0, 1, 8, 16), FogStack.resolve(state, "air", List.of("minecraft:the_end"), 176));
        // The water-only command above it does not take any air weight.
        assertEquals(new FogSetting(0, 1, 0, 0, 96), FogStack.resolve(state, "water", List.of("minecraft:the_end"), 176));
    }

    @Test
    void renderRelativeAndFixedSamplesAverageInBlocks() {
        final var relative = new FogState.Layer("test:relative", Map.of("air", new FogState.Distance(0.5F, 1, 0, true)));
        final var state = new FogState(List.of(), Map.of("minecraft:the_end", RED_BIOME, "minecraft:plains", relative), Map.of());
        final FogSetting setting = FogStack.resolve(state, "air", List.of("minecraft:the_end", "minecraft:plains"), 100);
        assertNotNull(setting);
        assertEquals(25F, setting.start(), 0.0001F);
        assertEquals(66F, setting.end(), 0.0001F);
    }

    @Test
    void undefinedMediumKeepsJavaFog() {
        final var state = new FogState(List.of(), Map.of("minecraft:the_end", RED_BIOME), Map.of());
        assertNull(FogStack.resolve(state, "air", List.of("minecraft:plains"), 176));
        assertNull(FogStack.resolve(state, "water", List.of("minecraft:the_end"), 176));
    }
}
