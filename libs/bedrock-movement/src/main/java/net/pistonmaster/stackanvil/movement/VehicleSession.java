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

package net.pistonmaster.stackanvil.movement;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** Accepts server epochs only for the current connection and tracks sampled input frames. */
public final class VehicleSession<L, C> {
    private final ToLongFunction<C> epoch;
    private final Function<C, ?> vehicle;
    private L owner;
    private C context;
    private long lastFrame = -1;

    public VehicleSession(ToLongFunction<C> epoch, Function<C, ?> vehicle) {
        this.epoch = epoch;
        this.vehicle = vehicle;
    }

    public void begin(final L listener) {
        if (this.owner != listener) {
            this.owner = listener;
            this.context = null;
            this.lastFrame = -1;
        }
    }

    public void end(final L listener) {
        if (this.owner == listener) {
            this.owner = null;
            this.context = null;
            this.lastFrame = -1;
        }
    }

    public boolean accept(final L listener, final C value) {
        if (this.owner == listener && (this.context == null || epoch.applyAsLong(value) > epoch.applyAsLong(this.context)
                || value.equals(this.context))) {
            final boolean changed = !Objects.equals(this.context == null ? null : vehicle.apply(this.context), vehicle.apply(value));
            this.context = value;
            return changed;
        }
        return false;
    }

    public C context(final L listener) {
        return this.owner == listener ? this.context : null;
    }

    public boolean canSample(long frame) {
        return frame >= 0 && frame > lastFrame;
    }

    public void sampled(long frame) {
        if (!canSample(frame)) throw new IllegalArgumentException("Frame already sampled");
        lastFrame = frame;
    }
}
