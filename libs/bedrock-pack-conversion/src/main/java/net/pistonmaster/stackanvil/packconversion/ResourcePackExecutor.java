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
package net.pistonmaster.stackanvil.packconversion;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Bounded background work that never falls back to the connection's event loop. */
public final class ResourcePackExecutor {

    private final ThreadPoolExecutor executor;
    private final Set<CompletableFuture<?>> tasks = new HashSet<>();

    public ResourcePackExecutor(final int workers, final int queuedTasks, final String threadName) {
        final int threads = Math.max(1, Math.min(workers, Runtime.getRuntime().availableProcessors()));
        this.executor = new ThreadPoolExecutor(threads, threads, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(queuedTasks), task -> {
            final Thread thread = new Thread(task, threadName);
            thread.setDaemon(true);
            return thread;
        }, new ThreadPoolExecutor.AbortPolicy());
    }

    public synchronized <T> CompletableFuture<T> submit(final Supplier<T> work) {
        final CompletableFuture<T> result = new CompletableFuture<>();
        this.tasks.add(result);
        result.whenComplete((value, error) -> {
            synchronized (this) {
                this.tasks.remove(result);
            }
        });
        try {
            this.executor.execute(() -> {
                if (result.isDone()) {
                    return;
                }
                try {
                    result.complete(work.get());
                } catch (final Throwable error) {
                    result.completeExceptionally(error);
                }
            });
        } catch (final RejectedExecutionException error) {
            result.completeExceptionally(error);
        }
        return result;
    }

    public void stop() {
        final Set<CompletableFuture<?>> waiting;
        synchronized (this) {
            this.executor.shutdownNow();
            waiting = Set.copyOf(this.tasks);
        }
        for (final CompletableFuture<?> task : waiting) {
            task.completeExceptionally(new CancellationException("Resource pack executor stopped"));
        }
    }

}
