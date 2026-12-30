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

package net.pistonmaster.stackanvil.environment;

import java.util.Map;

/** Queued network callbacks cannot restore a previous connection's resources or commands. */
public final class FogSession {
    private long generation;
    private FogState snapshot = FogState.EMPTY;
    private boolean biomeFog;

    public long begin(final boolean biomeFog) {
        this.biomeFog = biomeFog;
        this.snapshot = FogState.EMPTY;
        return ++this.generation;
    }

    public boolean accept(final long generation, final FogState snapshot) {
        if (generation != this.generation) return false;
        // Server commands still control visibility when the player prefers Java biome fog.
        this.snapshot = this.biomeFog ? snapshot : snapshot.layers().isEmpty() ? FogState.EMPTY
                : new FogState(snapshot.layers(), Map.of(), Map.of());
        return true;
    }

    public void clear() {
        this.begin(false);
    }

    public FogState snapshot() {
        return this.snapshot;
    }
}
