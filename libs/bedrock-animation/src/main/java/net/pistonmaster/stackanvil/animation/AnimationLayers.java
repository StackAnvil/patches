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

package net.pistonmaster.stackanvil.animation;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

public final class AnimationLayers {

    private AnimationLayers() {
    }

    @FunctionalInterface
    public interface Blend<T> {
        T apply(T base, T before, T after, float fraction);
    }

    public static <T> void blend(final Map<String, T> pose, final Map<String, T> before,
                                 final Map<String, T> after, final T identity, final float fraction, final Blend<T> blend) {
        final var names = new HashSet<>(before.keySet());
        names.addAll(after.keySet());
        for (final String name : names) {
            pose.put(name, blend.apply(pose.getOrDefault(name, identity), before.getOrDefault(name, identity),
                    after.getOrDefault(name, identity), fraction));
        }
    }

    /** Evaluate transitions in declaration order. Later conditions may have side effects. */
    public static <T> String transition(final List<T> rules, final Predicate<T> condition, final Function<T, String> target) {
        for (final T rule : rules) {
            if (condition.test(rule)) return target.apply(rule);
        }
        return null;
    }
}
