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
 * The per-frame fog state that native 1.26.60.5 keeps between frames (0x145372970): the previous result, the camera
 * medium flags, the water transition timer and the water surface reference.
 */
public final class FogFrame {
    /** Water fog keeps 0.3^seconds of the previous frame (0x145373dfb, powf with 0.3 at 0x14f07b9c4). */
    private static final float WATER_KEEP = 0.3F;

    private boolean initialized;
    private boolean water;
    private boolean lava;
    private boolean powderSnow;
    private FogSetting previous;
    private boolean transitioning;
    private float elapsed;
    private float surface;

    /** Forgets the previous frame, so the next target applies at once and a water camera starts a new transition. */
    public void reset() {
        this.initialized = false;
        this.water = false;
        this.lava = false;
        this.powderSnow = false;
        this.previous = null;
        this.transitioning = false;
    }

    /**
     * Advances one frame.
     *
     * @param target the resolved, clock-modulated setting for the selected medium
     * @param transition the resolved, clock-modulated water transition, used only while the camera is in water
     * @param seconds the time since the previous frame
     * @param cameraY the camera height
     * @param seaLevel the dimension's sea level
     * @return the fog to render this frame, before the final distance cap
     */
    public FogSetting advance(final boolean water, final boolean lava, final boolean powderSnow, FogSetting target,
                       final FogTransition transition, final float seconds, final float cameraY, final int seaLevel) {
        final boolean entering = water && !this.water;
        if (water != this.water) {
            // A camera that enters water restarts the transition and one that leaves water ends it (0x145373648).
            // The timer adds each frame time (0x1453737f9) and the transition ends at max_seconds (0x1453738fa).
            this.transitioning = water;
            this.elapsed = 0F;
        }
        FogSetting initial = null;
        float share = 0F;
        if (this.transitioning) {
            this.elapsed += seconds;
            if (transition.maxSeconds() <= this.elapsed) {
                this.transitioning = false;
            } else {
                initial = transition.initial();
                share = transition.share(this.elapsed);
            }
        }
        if (water) {
            // The surface reference is taken on the first frame in water (0x145373a79..0x145373acf).
            if (!this.water) this.surface = Math.max(seaLevel, cameraY);
            final float depth = depthScale(this.surface - (float) Math.floor(cameraY));
            target = target.scaleDistance(depth);
            if (initial != null) initial = initial.scaleDistance(depth);
        }

        final boolean changed = !this.initialized || water != this.water || lava != this.lava || powderSnow != this.powderSnow;
        final FogSetting blended = initial == null ? target : initial.toward(target, share);
        final FogSetting result;
        if (changed || this.previous == null) {
            // A medium change snaps (0x145373cd6..0x145373d0f): the first water frame shows the initial setting, while
            // the next frame blends from the transition's current mix (0x145373fef).
            result = initial == null ? target : initial;
            this.previous = entering ? blended : result;
        } else {
            result = this.previous.toward(blended, rate(water, lava || powderSnow, seconds));
            this.previous = result;
        }
        this.initialized = true;
        this.water = water;
        this.lava = lava;
        this.powderSnow = powderSnow;
        return result;
    }

    /**
     * Native moves air and weather fog 1% per frame (0.01 at 0x14f0b7770), takes lava and powder snow fog at once and
     * moves water fog by 1 - 0.3^seconds (0x145373dbd..0x145373e1d).
     */
    public static float rate(final boolean water, final boolean otherFluid, final float seconds) {
        if (water) {
            if (seconds < 0F) return 0F;
            final float rate = 1F - (float) Math.pow(WATER_KEEP, seconds);
            return Float.isNaN(rate) ? 0F : rate;
        }
        return otherFluid ? 1F : FogSetting.AIR_RATE;
    }

    /**
     * Native shortens water fog by depth below the surface reference (0x145373ad8..0x145373b22): linearly from the
     * full distance at the surface to a third of it 40 blocks down.
     */
    public static float depthScale(final float depth) {
        if (depth >= 40F) return 1F / 3F;
        if (depth > 0F) return depth / -40F * 0.6666666F + 1F; // 0x3f2aaaaa at 0x14f245e48
        return 1F;
    }
}
