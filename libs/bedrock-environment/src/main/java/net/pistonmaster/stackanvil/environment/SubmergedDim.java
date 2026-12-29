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

/**
 * Native dims the fog color by the camera brightness while the camera is in water, lava or powder snow (flag +0x969).
 * The tick updater 0x145366450 moves the factor 10% per tick toward 0.5 + 0.5 * brightness in those media and toward 1
 * elsewhere and in the End, keeping the previous tick's value at +0x420 beside the current one at +0x41c. The fog
 * reader multiplies the target color by it (0x145373c6e..0x145373ca4) before the blend.
 */
public final class SubmergedDim {
    private float current = 1F;
    private float previous = 1F;

    public void reset() {
        this.current = 1F;
        this.previous = 1F;
    }

    /**
     * @param medium whether the camera is in water, lava or powder snow
     * @param end whether the camera is in the End
     * @param brightness the dimension brightness ramp at the camera's light level, after sky darkening
     */
    public void tick(final boolean medium, final boolean end, final float brightness) {
        this.previous = this.current;
        final float target = medium && !end ? 0.5F + 0.5F * brightness : 1F;
        this.current += (target - this.current) * 0.1F;
    }

    public float factor(final float partialTick) {
        return this.previous + partialTick * (this.current - this.previous);
    }
}
