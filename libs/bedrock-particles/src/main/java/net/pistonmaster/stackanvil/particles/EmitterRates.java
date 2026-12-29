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

package net.pistonmaster.stackanvil.particles;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public final class EmitterRates<T> {
    public enum Kind { INSTANT, STEADY, MANUAL }
    public record Rate<T>(Kind kind, T expression, T capacity) {}
    public interface Evaluator<T> {
        float evaluate(T expression, float fallback);
    }

    private static final Set<String> COMPONENTS = Set.of(
            "minecraft:emitter_initialization", "minecraft:emitter_lifetime_events", "minecraft:emitter_lifetime_once",
            "minecraft:emitter_lifetime_looping", "minecraft:emitter_lifetime_expression",
            "minecraft:emitter_rate_instant", "minecraft:emitter_rate_steady", "minecraft:emitter_rate_manual",
            "minecraft:emitter_local_space",
            "minecraft:emitter_shape_point", "minecraft:emitter_shape_custom",
            "minecraft:emitter_shape_box", "minecraft:emitter_shape_sphere",
            "minecraft:emitter_shape_disc", "minecraft:emitter_shape_entity_aabb",
            "minecraft:particle_initialization", "minecraft:particle_initial_speed",
            "minecraft:particle_initial_spin", "minecraft:particle_lifetime_expression", "minecraft:particle_lifetime_events",
            "minecraft:particle_motion_dynamic", "minecraft:particle_motion_parametric", "minecraft:particle_motion_collision",
            "minecraft:particle_appearance_billboard", "minecraft:particle_appearance_tinting",
            "minecraft:particle_appearance_lighting", "minecraft:particle_kill_plane",
            "minecraft:particle_expire_if_in_blocks", "minecraft:particle_expire_if_not_in_blocks");

    public static void validate(Iterable<String> components) throws IOException {
        for (String component : components)
            if (!COMPONENTS.contains(component)) throw new IOException("Unsupported particle component: " + component);
    }

    private float remainder, cachedRate;
    private int maximum, emitted;

    public void reset(int limit) {
        this.maximum = limit;
        this.emitted = 0;
    }

    public void emitted() { this.emitted++; }
    public int maximum() { return this.maximum; }

    public int requests(final float seconds, final boolean serverParticle, final List<Rate<T>> rates, final Evaluator<T> environment) {
        if (serverParticle) {
            this.maximum = manualLimit(rates, environment);
            return 1;
        }
        int requested = 0;
        // Native components share emitter capacity and rate state, and sum requests in resource order.
        for (final Rate<T> rate : rates) {
            switch (rate.kind) {
                case INSTANT -> {
                    if (this.emitted == 0) {
                        requested += boundedCount(environment.evaluate(rate.expression, 10), 1000);
                        this.maximum = 1000;
                    }
                }
                case STEADY -> {
                    if (this.maximum == 0) {
                        this.maximum = boundedCount(environment.evaluate(rate.capacity, 50), 1000);
                        this.cachedRate = Math.max(0, environment.evaluate(rate.expression, 1));
                    }
                    final float elapsed = this.remainder + seconds;
                    final float interval = 1F / this.cachedRate;
                    final float count = this.cachedRate > 0 ? (float) Math.floor(elapsed / interval) : 0;
                    this.remainder = this.cachedRate > 0 ? elapsed % interval : elapsed;
                    if (count > 0) {
                        requested += boundedCount(count, 1000);
                        this.cachedRate = Math.max(0, environment.evaluate(rate.expression, 1));
                    }
                }
                case MANUAL -> { }
            }
        }
        return requested;
    }

    public int manualLimit(final List<Rate<T>> rates, final Evaluator<T> environment) {
        int limit = 0;
        for (final Rate<T> rate : rates)
            if (rate.kind == Kind.MANUAL)
                limit = Math.max(limit, manualCapacity(environment.evaluate(rate.expression, 50)));
        return limit;
    }

    public static int manualCapacity(final float value) {
        // Native converts through unsigned 64-bit before applying the 2,000-particle cap.
        return !Float.isFinite(value) || value <= -1 || value >= 2000 ? 2000 : (int) value;
    }
    public static int boundedCount(final float value, final int maximum) {
        return Float.isFinite(value) ? (int) Math.clamp(value, 0, maximum) : 0;
    }
}
