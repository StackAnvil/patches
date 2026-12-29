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
package net.pistonmaster.stackanvil.biomes;

public record VegetationColor(int wetWarm, int wetCold, int dryWarm, int dryCold) {
    public static final VegetationColor GRASS = new VegetationColor(0x47D033, 0x6CB493, 0xBFB655, 0x80B497);
    public static final VegetationColor FOLIAGE = new VegetationColor(0x1ABF00, 0x4BA875, 0xAEA42A, 0x60A17B);

    public int color(final float temperature, final float downfall) {
        final float warmth = Math.clamp(temperature, 0F, 1F);
        final float humidity = warmth * Math.clamp(downfall, 0F, 1F);
        // The native lookup truncates to a byte but interpolates on a 256-wide grid.
        final float dry = (int) ((1F - humidity) * 255) / 256F;
        final float cold = (int) ((1F - warmth) * 255) / 256F;
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            final float wet = mix(this.wetWarm, this.wetCold, shift, cold);
            final float arid = mix(this.dryWarm, this.dryCold, shift, cold);
            color |= (int) (((1F - dry) * wet + dry * arid) * 255) << shift;
        }
        return color;
    }

    private static float mix(final int warm, final int cool, final int shift, final float cold) {
        return (1F - cold) * ((warm >> shift & 255) / 255F) + cold * ((cool >> shift & 255) / 255F);
    }

}
