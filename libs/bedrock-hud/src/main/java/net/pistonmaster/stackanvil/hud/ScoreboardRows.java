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
package net.pistonmaster.stackanvil.hud;

import java.util.List;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.Comparator;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public final class ScoreboardRows {

    private ScoreboardRows() {
    }

    public static <T> boolean refresh(List<T> entries, Function<T, String> name, Function<T, String> profile,
                                      Consumer<T> refresh, Predicate<T> visible, Consumer<String> resetProfile,
                                      Consumer<T> resetSidebar, Consumer<T> publish) {
        final List<T> changed = new ArrayList<>();
        for (final T entry : entries) {
            final String previousName = name.apply(entry);
            final String previousProfile = profile.apply(entry);
            refresh.accept(entry);
            final boolean labelChanged = !previousName.equals(name.apply(entry));
            final boolean profileChanged = !Objects.equals(previousProfile, profile.apply(entry));
            if (profileChanged) {
                resetProfile.accept(previousProfile);
            }
            if (labelChanged || profileChanged) {
                if (!visible.test(entry)) {
                    resetSidebar.accept(entry);
                }
                changed.add(entry);
            }
        }
        // Clear all former owners first so swapped profiles cannot remove a new score.
        for (final T entry : changed) {
            publish.accept(entry);
        }
        return !changed.isEmpty();
    }

    public static <T> List<T> sidebar(Collection<T> entries, boolean ascending, Predicate<T> visible,
                                      ToIntFunction<T> score, Function<T, String> name) {
        Comparator<T> order = Comparator.comparingInt(score);
        if (!ascending) order = order.reversed();
        return entries.stream().filter(visible).sorted(order.thenComparing(name)).toList();
    }
}
