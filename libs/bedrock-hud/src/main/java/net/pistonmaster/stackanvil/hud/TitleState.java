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

import java.util.function.LongSupplier;

/** Published text outlives the visible title. Subtitles received after expiry wait for the next title. */
public final class TitleState {
    public enum Event { TITLE, SUBTITLE, TIMES, RESET, CLEAR }
    public record Update(boolean restart, boolean visible, Timing timing) {}

    private static final long NANOS_PER_TICK = 50_000_000L;

    private final LongSupplier clock;
    private String title = "";
    private String subtitle = "";
    private String staged = "";
    private Timing configuredTiming = Timing.DEFAULT;
    private Timing activeTiming = Timing.DEFAULT;
    private long periodEnd;
    private boolean period;
    private boolean factory;
    private boolean nativeTitle;

    public TitleState(LongSupplier clock) {
        this.clock = clock;
    }

    public String title() { return title; }
    public String subtitle() { return subtitle; }
    public Timing configuredTiming() { return configuredTiming; }

    /** Returns null if only staged text or future timing changed. */
    public Update update(Event type, String text, int in, int hold, int out) {
        final boolean restart;
        switch (type) {
            case TITLE -> {
                // Native factory creation (event 13, 0x144b6ea70) clears the staged strings it consumes.
                this.title = text;
                this.subtitle = this.staged;
                this.staged = "";
                this.activeTiming = this.configuredTiming;
                this.periodEnd = this.clock.getAsLong() + this.activeTiming.ticks() * NANOS_PER_TICK;
                this.period = true;
                this.factory = true;
                restart = true;
            }
            case SUBTITLE -> {
                if (!this.inPeriod()) {
                    this.staged = text;
                    return null;
                }
                this.subtitle = text;
                if (!this.factory) {
                    return null;
                }
                restart = false;
            }
            case TIMES -> {
                // Native title instances retain the timing captured when their factory was created.
                this.configuredTiming = this.configuredTiming.update(in, hold, out);
                return null;
            }
            case CLEAR -> {
                this.staged = "";
                this.factory = false;
                restart = false;
            }
            case RESET -> {
                // Reset leaves the visible factory and published text; it changes the timing of later titles.
                this.configuredTiming = Timing.DEFAULT;
                return null;
            }
            default -> {
                return null;
            }
        }
        return new Update(restart, factory && !title.isEmpty(), activeTiming);
    }

    /** Returns true when the host needs to clear the previously resolved scene. */
    public boolean present(boolean resolved) {
        boolean clear = nativeTitle && !resolved;
        nativeTitle = resolved;
        return clear;
    }

    private boolean inPeriod() {
        if (this.period && this.clock.getAsLong() - this.periodEnd >= 0) {
            this.period = false;
            this.factory = false;
            this.nativeTitle = false;
        }
        return this.period;
    }

    public record Timing(int fadeIn, int stay, int fadeOut) {

        private static final Timing DEFAULT = new Timing(10, 70, 20);

        private Timing update(final int in, final int hold, final int out) {
            return new Timing(in < 0 ? this.fadeIn : Math.min(in, 72000),
                    hold < 0 ? this.stay : Math.min(hold, 72000),
                    out < 0 ? this.fadeOut : Math.min(out, 72000));
        }

        public int ticks() {
            return this.fadeIn + this.stay + this.fadeOut;
        }

    }

}
