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
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.function.Predicate;

/** Removes dead emitters before capturing the native manager's update batch. */
public final class BedrockParticleFrames {
    private BedrockParticleFrames() {}

    public static <T> void advance(final List<T> emitters, final ParticlePopulation counts,
                            final Function<T, String> effect, final Predicate<T> alive,
                            final Consumer<T> retire, final Consumer<T> update, final ToIntFunction<T> population) {
        final var batch = batch(emitters, alive, emitter -> {
            counts.removed(effect.apply(emitter));
            retire.accept(emitter);
        });
        final Map<String, Long> particles = new HashMap<>();
        for (final T emitter : batch) {
            update.accept(emitter);
            // Sample each emitter immediately after its update, before later callbacks can change its population.
            particles.merge(effect.apply(emitter), (long) population.applyAsInt(emitter), Long::sum);
        }
        counts.publish(particles);
    }

    public static <T> List<T> batch(final List<T> emitters, final Predicate<T> alive, final Consumer<T> retire) {
        int index = 0;
        while (index < emitters.size()) {
            if (alive.test(emitters.get(index))) {
                index++;
            } else {
                final T retired = emitters.get(index);
                final T last = emitters.removeLast();
                if (index < emitters.size()) emitters.set(index, last);
                retire.accept(retired);
            }
        }
        return List.copyOf(emitters);
    }
}
