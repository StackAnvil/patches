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

import org.joml.Vector4f;

/** Inputs to the classic Bedrock 1.26.60 light-image builders. */
public final class BedrockLightmapMath {
    private static final float[] BRIGHTNESS = {
        0F, 0.017543857917189598F, 0.03703703731298447F, 0.05882352590560913F,
        0.0833333283662796F, 0.1111111268401146F, 0.1428571194410324F, 0.1794871985912323F,
        0.2222222536802292F, 0.2727273106575012F, 0.3333333432674408F, 0.4074074327945709F,
        0.5000000596046448F, 0.6190476417541504F, 0.7777777314186096F, 1F
    };
    private static final BedrockLightmapParameters.Color WHITE = new BedrockLightmapParameters.Color(1F, 1F, 1F, 1F);
    private static final BedrockLightmapParameters.Color NO_SUNRISE = new BedrockLightmapParameters.Color(0F, 0F, 0F, 0F);
    private static final BedrockLightmapParameters.Levels OVERWORLD_LEVELS = new BedrockLightmapParameters.Levels(BRIGHTNESS);
    private static final BedrockLightmapParameters.Levels NETHER_LEVELS = netherLevels();

    // Use the client's 16-bit phase lookup, including truncation before masking.
    private static final float[] SINE = new float[65536];

    static {
        for (int i = 0; i < SINE.length; i++) SINE[i] = (float) Math.sin(i * Math.PI * 2.0 / SINE.length);
    }

    private static float sin(float radians) {
        return SINE[(int) (radians * 10430.378F) & 65535];
    }

    private static float cos(float radians) {
        return SINE[(int) (radians * 10430.378F + 16384F) & 65535];
    }

    private BedrockLightmapMath() {
    }

    public static BedrockLightmapParameters.Levels levels(final boolean nether) {
        return nether ? NETHER_LEVELS : OVERWORLD_LEVELS;
    }

    private static BedrockLightmapParameters.Levels netherLevels() {
        final float[] levels = BRIGHTNESS.clone();
        for (int index = 0; index < levels.length; index++) levels[index] = Math.clamp(levels[index] + 0.1F, 0F, 1F);
        return new BedrockLightmapParameters.Levels(levels);
    }

    public static Sky sky(final boolean nether, final long time, final float rain, final float thunder) {
        if (nether) return new Sky(WHITE, 1F);
        final float angle = overworldAngle(time, 1F);
        return new Sky(sunrise(angle), skyFactor(angle, rain, thunder));
    }

    public record Sky(BedrockLightmapParameters.Color color, float factor) {
    }

    public static float overworldAngle(final long time, final float partialTick) {
        float fraction = ((time % 24000L) + partialTick) / 24000F - 0.25F;
        if (fraction < 0F) fraction += 1F;
        if (fraction > 1F) fraction -= 1F;
        final float eased = 1F - (cos(fraction * (float) Math.PI) + 1F) * 0.5F;
        return fraction + (eased - fraction) / 3F;
    }

    public static float skyFactor(final float angle, final float rain, final float thunder) {
        final float daylight = 1F - Math.clamp(1F - ((float) Math.cos(angle * ((float) Math.PI * 2F)) * 2F + 0.2F), 0F, 1F);
        return 0.2F + 0.8F * (daylight * (1F - 0.3125F * thunder) * (1F - 0.3125F * rain));
    }

    public static BedrockLightmapParameters.Color sunrise(final float angle) {
        final float cosine = cos(angle * ((float) Math.PI * 2F));
        if (Math.abs(cosine) > 0.4F) return NO_SUNRISE;
        final float progress = cosine / 0.4F * 0.5F + 0.5F;
        final float alpha = 1F - (1F - sin(progress * (float) Math.PI)) * 0.99F;
        return new BedrockLightmapParameters.Color(progress * 0.3F + 0.7F, progress * progress * 0.7F + 0.2F, 0.2F, alpha * alpha);
    }

    public static float nightVision(final int duration) {
        if (duration == -1 || duration > 200) return 1F;
        return sin((duration - 1F) * (float) Math.PI * 0.2F) * 0.3F + 0.7F;
    }

    /**
     * Brightens lava fog by night vision. Unlike Java, native normalizes a fog color with a zero channel and ignores
     * blindness and darkness here: paired 1.26.60.5 Fancy frames draw lava fog (76, 13, 0) as (255, 43, 0) with night
     * vision alone and with either effect.
     */
    public static void lavaNightVision(final Vector4f color, final float strength) {
        final float maximum = Math.max(color.x, Math.max(color.y, color.z));
        if (maximum <= 0F) return;
        final float gain = 1F + strength * (1F / maximum - 1F);
        color.set(color.x * gain, color.y * gain, color.z * gain, color.w);
    }

    public static float darknessPulse(final long worldTick, final float partialTick, final float intensity) {
        return darknessPulse(worldTick, partialTick, intensity, false);
    }

    /** The End image builder scales the same cosine pulse by 0.2 instead of 0.45. */
    public static float darknessPulse(final long worldTick, final float partialTick, final float intensity, final boolean end) {
        final float scale = end ? 0.2F : 0.45F;
        return Math.max((float) Math.cos((worldTick - partialTick) * 0.07853981852531433F) * scale * intensity, 0F);
    }
}
