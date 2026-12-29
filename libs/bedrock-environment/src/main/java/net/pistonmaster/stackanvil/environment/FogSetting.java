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

/** A resolved fog color and its start and end distances in blocks. */
public record FogSetting(float red, float green, float blue, float start, float end) {
    /** Native 1.26.60.5 moves dry-air fog 1% of the way to its target each frame (0x145373dd8, 0.01 at 0x14f0b7770). */
    public static final float AIR_RATE = 0.01F;

    public FogSetting withColor(final float red, final float green, final float blue) {
        return new FogSetting(red, green, blue, this.start, this.end);
    }

    public FogSetting scaleDistance(final float scale) {
        return new FogSetting(this.red, this.green, this.blue, this.start * scale, this.end * scale);
    }

    /** Matches the native operand order: colors use target * f + previous * (1 - f), distances previous + (target - previous) * f. */
    public FogSetting toward(final FogSetting target, final float rate) {
        final float keep = 1F - rate;
        return new FogSetting(target.red * rate + keep * this.red, target.green * rate + keep * this.green,
            target.blue * rate + keep * this.blue, (target.start - this.start) * rate + this.start,
            (target.end - this.end) * rate + this.end);
    }
}
