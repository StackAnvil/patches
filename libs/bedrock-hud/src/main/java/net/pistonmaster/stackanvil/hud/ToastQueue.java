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


import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Orders toasts like the 1.26.60.5 ToastManager: first in, first out, one popup at a time. A toast
 * slides out once its display time has passed since it started showing, and the next toast starts after the
 * 0.4 s slide-out ends. A ToastRequest toast shows for the 3 s default duration including the slide-in.
 */
public class ToastQueue {

    public static final int DISPLAY_TICKS = 60;
    public static final int SLIDE_OUT_TICKS = 8;
    // The native queue has no limit. This bound only protects the proxy from a server that floods toasts.
    private static final int MAX_QUEUED = 1024;

    private final Deque<Request> queued = new ArrayDeque<>();
    private Request current;
    private Phase phase;
    private int elapsed;
    private int sceneAge;
    private int displayTicks;
    private int cycleElapsed;

    public enum Phase { IN, OUT }

    public Step add(final Request request) {
        if (request instanceof RecipeUnlock recipes) {
            // ToastManager::push (0x140fa39a0) merges into the shown recipe toast unless it is sliding out,
            // then into the first queued one.
            if (this.current instanceof RecipeUnlock shown && this.phase == Phase.IN) {
                shown.append(recipes);
                this.elapsed = 0;
                this.cycleElapsed = 0;
                this.displayTicks = shown.restart();
                return this.update();
            }
            for (final Request waiting : this.queued) {
                if (waiting instanceof RecipeUnlock queuedRecipes) {
                    queuedRecipes.append(recipes);
                    return null;
                }
            }
        }
        if (this.queued.size() >= MAX_QUEUED) {
            return null;
        }
        this.queued.addLast(request);
        return this.current == null ? this.next() : null;
    }

    /** Advances one tick. Returns the change to present, or null when the screen keeps its toast. */
    public Step tick() {
        if (this.current == null) {
            return this.next();
        }
        this.elapsed++;
        this.sceneAge++;
        if (this.phase == Phase.IN && this.elapsed >= this.displayTicks) {
            this.phase = Phase.OUT;
            this.elapsed = 0;
            return new Step(this.current, Phase.OUT);
        }
        if (this.phase == Phase.IN && this.current instanceof RecipeUnlock recipes
                && ++this.cycleElapsed * 50 > recipes.intervalMillis()) {
            this.cycleElapsed = 0;
            if (recipes.advance()) {
                return this.update();
            }
        }
        if (this.phase == Phase.OUT && this.elapsed >= SLIDE_OUT_TICKS) {
            // The native manager takes the next toast on its following update.
            this.current = null;
        }
        return null;
    }

    private Step next() {
        this.current = this.queued.pollFirst();
        if (this.current == null) {
            return null;
        }
        this.phase = Phase.IN;
        this.elapsed = 0;
        this.sceneAge = 0;
        this.cycleElapsed = 0;
        this.displayTicks = this.current instanceof RecipeUnlock recipes ? recipes.restart() : DISPLAY_TICKS;
        return new Step(this.current, Phase.IN, false, this.displayTicks + SLIDE_OUT_TICKS);
    }

    /** The frontend counts a replaced scene's lifetime from its slide-in, so updates keep that origin. */
    private Step update() {
        return new Step(this.current, Phase.IN, true, this.sceneAge + this.displayTicks - this.elapsed + SLIDE_OUT_TICKS);
    }

    public sealed interface Request permits Toast, RecipeUnlock {
    }

    public record Toast(String title, String content) implements Request {
    }

    public record RecipeEntry(String item, String descriptionKey) { }

    /**
     * A toast type 13 recipe toast. The 1.26.60.5 recipe toast data (0x140fa14bc) cycles one entry every 800 ms,
     * or every 400 ms for more than 4 entries, through at most 30 entries, then stops on the 31st. It shows for
     * the entries' cycle time, at least 3195 ms. A cycle longer than 12 s shows for 13.5 s instead (0x140f99b50).
     */
    public static final class RecipeUnlock implements Request {

        public static final int SHOWN_ENTRIES = 30;

        private final List<RecipeEntry> items = new ArrayList<>();
        private int index;

        public RecipeUnlock(final List<RecipeEntry> items) {
            this.items.addAll(items);
        }

        /** Result icons and station descriptions in unlock order. */
        public List<RecipeEntry> items() {
            return List.copyOf(this.items);
        }

        public int index() {
            return this.index;
        }

        /** The number of entries left out of the cycle, shown as "+N more recipes" on the last cycle entry. */
        public int moreRecipes() {
            return this.index == SHOWN_ENTRIES && this.items.size() > SHOWN_ENTRIES ? this.items.size() - SHOWN_ENTRIES : 0;
        }

        int intervalMillis() {
            return this.items.size() > 4 ? 400 : 800;
        }

        private void append(final RecipeUnlock recipes) {
            this.items.addAll(recipes.items);
        }

        private int restart() {
            this.index = 0;
            return this.displayTicks();
        }

        private int displayTicks() {
            final long cycle = (long) this.items.size() * this.intervalMillis();
            final long millis = cycle < 3195 ? 3195 : cycle > 12000 ? 13500 : cycle;
            // The native manager hides the toast on the first update after its deadline.
            return (int) (millis / 50 + 1);
        }

        private boolean advance() {
            if (this.items.size() > SHOWN_ENTRIES && this.index == SHOWN_ENTRIES || this.items.size() < 2) {
                return false;
            }
            this.index = (this.index + 1) % this.items.size();
            return true;
        }

    }

    /** One scene to present. An update replaces the shown scene without restarting its slide-in. */
    public record Step(Request toast, Phase phase, boolean update, int ticks) {

        public Step(final Request toast, final Phase phase) {
            this(toast, phase, false, phase == Phase.IN ? DISPLAY_TICKS + SLIDE_OUT_TICKS : SLIDE_OUT_TICKS);
        }

    }

}
