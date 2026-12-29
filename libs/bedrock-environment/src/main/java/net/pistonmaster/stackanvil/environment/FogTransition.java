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

/** A resolved {@code transition_fog}: the initial setting in blocks and its timing. */
public record FogTransition(FogSetting initial, float minPercent, float midSeconds, float midPercent, float maxSeconds) {
    /** The zeroed native default (0x152945780), which ends on the first frame. */
    public static final FogTransition NONE = new FogTransition(new FogSetting(0, 0, 0, 0, 0), 0, 0, 0, 0);

    public FogTransition withInitial(final FogSetting initial) {
        return new FogTransition(initial, this.minPercent, this.midSeconds, this.midPercent, this.maxSeconds);
    }

    /**
     * The share of the full setting after {@code elapsed} seconds (0x14537381a..0x145373a6c). Without a positive
     * mid point the share rises linearly to max_seconds, or stays 1 for a negative mid point. Otherwise it rises to
     * mid_percent at mid_seconds and then to 1 at max_seconds. The share never drops below min_percent.
     */
    public float share(final float elapsed) {
        float share = 1F;
        if (this.midSeconds < this.maxSeconds) {
            if (this.midSeconds == 0F) {
                share = clamp(elapsed / this.maxSeconds);
            } else if (this.midSeconds > 0F) {
                final float late = elapsed >= this.midSeconds ? clamp((elapsed - this.midSeconds) / (this.maxSeconds - this.midSeconds)) : 0F;
                share = this.midPercent * (clamp(elapsed / this.midSeconds) - late) + late;
            }
        }
        return Math.max(share, this.minPercent);
    }

    private static float clamp(final float value) {
        return value > 1F ? 1F : Math.max(value, 0F);
    }
}
