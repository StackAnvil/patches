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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/** Resolves child definitions before playback, including cycles and unavailable handles. */
public final class BedrockParticleGraph {
    private BedrockParticleGraph() {}

    public static CompletableFuture<Void> load(final String root, final int limit,
            final Function<String, CompletableFuture<Set<String>>> resolver, final Executor executor) {
        return load(List.of(root), limit, new LinkedHashSet<>(), resolver, executor);
    }

    private static CompletableFuture<Void> load(final List<String> names, final int limit, final Set<String> visited,
            final Function<String, CompletableFuture<Set<String>>> resolver, final Executor executor) {
        final List<CompletableFuture<Set<String>>> pending = new ArrayList<>();
        for (final String name : names) {
            if (!visited.add(name)) continue;
            if (visited.size() > limit)
                return CompletableFuture.failedFuture(new IOException("Particle dependency graph exceeds its limit"));
            // Missing child handles suppress that child, not the source event's expression.
            pending.add(resolver.apply(name).handle((children, error) -> error == null ? children : Set.of()));
        }
        if (pending.isEmpty()) return CompletableFuture.completedFuture(null);
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).thenComposeAsync(_ -> {
            final Set<String> children = new LinkedHashSet<>();
            for (final var future : pending) children.addAll(future.join());
            children.removeAll(visited);
            return load(List.copyOf(children), limit, visited, resolver, executor);
        }, executor);
    }
}
