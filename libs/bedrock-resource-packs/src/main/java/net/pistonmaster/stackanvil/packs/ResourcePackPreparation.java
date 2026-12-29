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
package net.pistonmaster.stackanvil.packs;

import java.util.concurrent.Executor;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Function;
import java.util.function.Consumer;

/** Keeps connection ownership checks and publication on the event loop while preparing packs in workers. */
public final class ResourcePackPreparation {

    private ResourcePackPreparation() {
    }

    public static <T> void prepare(final Function<Supplier<T>, CompletableFuture<T>> workers, final Executor eventLoop, final BooleanSupplier current,
                            final Supplier<T> work, final BiConsumer<T, Throwable> complete, final Consumer<Throwable> failed) {
        if (!current.getAsBoolean()) {
            return;
        }
        workers.apply(work).whenComplete((value, error) -> eventLoop.execute(() -> {
            if (current.getAsBoolean()) {
                try {
                    complete.accept(value, error);
                } catch (final Throwable publicationError) {
                    failed.accept(publicationError);
                }
            }
        }));
    }

}
