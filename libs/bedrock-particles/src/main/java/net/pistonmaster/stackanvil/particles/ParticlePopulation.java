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

import java.util.HashMap;
import java.util.Map;

/** Live registration counts and particle populations published after a complete manager batch. */
public class ParticlePopulation {
    private final Map<String, Long> emitters = new HashMap<>();
    private Map<String, Long> particles = Map.of();
    private long totalEmitters, totalParticles;

    public void created(final String effect) {
        this.emitters.merge(effect, 1L, Long::sum);
        this.totalEmitters++;
    }

    public void removed(final String effect) {
        final long remaining = this.emitters.getOrDefault(effect, 0L) - 1;
        if (remaining < 0) throw new IllegalStateException("Particle emitter was not registered");
        if (remaining == 0) this.emitters.remove(effect);
        else this.emitters.put(effect, remaining);
        this.totalEmitters--;
    }

    public void publish(final Map<String, Long> particles) {
        this.particles = Map.copyOf(particles);
        this.totalParticles = 0;
        for (final long count : this.particles.values()) this.totalParticles += count;
    }

    public long emitters(String effect) { return this.emitters.getOrDefault(effect, 0L); }
    public long particles(String effect) { return this.particles.getOrDefault(effect, 0L); }
    public long totalEmitters() { return this.totalEmitters; }
    public long totalParticles() { return this.totalParticles; }

    public void clear() {
        this.emitters.clear();
        this.particles = Map.of();
        this.totalEmitters = this.totalParticles = 0;
    }

    /** Native callbacks convert an unsigned 64-bit count to float32. */
    public static float asFloat(final long count) {
        return count >= 0 ? (float) count : (float) ((count >>> 1) | (count & 1)) * 2F;
    }
}
