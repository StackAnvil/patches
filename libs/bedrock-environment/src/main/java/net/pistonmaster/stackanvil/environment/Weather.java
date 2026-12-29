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

public final class Weather {

    private Weather() {
    }

    public record SkyColor(float x, float y, float z) {}

    private static float lerp(final float factor, final float start, final float end) {
        return start + factor * (end - start);
    }

    public static SkyColor applySunrise(final SkyColor color, final float angle, final float lookX, final float lookY,
                             final float weather) {
        final float radians = angle * ((float) Math.PI * 2F);
        final float cosine = (float) Math.cos(radians);
        if (cosine < -0.1F) return color;
        final float horizon = 1F + Math.min(cosine, 0F) / 0.1F;
        final float facing = lookY * cosine - lookX * (float) Math.sin(radians);
        final float direction = (facing + 1F) * 0.5F * horizon;
        final float clear = 1F - weather;
        final var sunrise = BedrockLightmapMath.sunrise(angle);
        final float tint = cutoff(direction, 0.35F) * clear * sunrise.alpha();
        final float shade = cutoff(direction, 0.9F) * clear * 0.2F;
        return new SkyColor(
                Math.clamp(lerp(tint, color.x, sunrise.red()) - shade, 0F, 1F),
                Math.clamp(lerp(tint, color.y, sunrise.green()) - shade, 0F, 1F),
                Math.clamp(lerp(tint, color.z, sunrise.blue()) - shade, 0F, 1F)
        );
    }

    private static float cutoff(final float direction, final float threshold) {
        return (Math.clamp(direction, threshold, 1F) - threshold) / (1F - threshold);
    }

    public static float weatherWeight(final float previous, final float rain, final int wetSamples) {
        final float target = Math.clamp(0.1F * rain * wetSamples, 0F, 1F);
        return 0.99F * previous + 0.01F * target;
    }

    public static FogSetting weatherBlend(final FogSetting air, final FogSetting weather, final float weight) {
        final float keep = 1F - weight;
        return new FogSetting(air.red() * keep + weather.red() * weight, air.green() * keep + weather.green() * weight,
            air.blue() * keep + weather.blue() * weight, air.start() * keep + weather.start() * weight,
            air.end() * keep + weather.end() * weight);
    }

    public static boolean cloudFog(final boolean overworld, final boolean fancy, final boolean clearFluid,
                                   final float rain, final float thunder, final boolean obscured,
                                   final boolean bossFog, final int effectiveChunks) {
        return overworld && fancy && clearFluid && rain <= 0F && thunder <= 0F && !obscured && !bossFog && effectiveChunks >= 5;
    }
}
