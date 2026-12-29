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
package net.pistonmaster.stackanvil.biomes;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Collections;

public final class BiomeIds {

    private BiomeIds() {
    }

    public static final int FIRST_CUSTOM_ID = 30000;
    public static final int NO_ID = 65535;

    @FunctionalInterface
    public interface Errors {
        IllegalArgumentException create(String key, String... arguments);
    }

    public static final class Registry {
        private final Map<Integer, String> custom = new LinkedHashMap<>();
        private Boolean explicit;

        public void add(String name, int requested, Errors errors) {
            final boolean hasId = requested != NO_ID;
            if (explicit != null && explicit != hasId) {
                throw errors.create("MixedIdPresence");
            }
            final int id = hasId ? requested : FIRST_CUSTOM_ID + custom.size();
            if (id < FIRST_CUSTOM_ID || id >= NO_ID) {
                throw errors.create("ReservedRange", name, "30000", "65534");
            }
            final String previous = custom.putIfAbsent(id, name);
            if (previous != null) {
                throw errors.create("IdDuplication", name, previous);
            }
            explicit = hasId;
        }

        public Map<Integer, String> entries() {
            return Collections.unmodifiableMap(custom);
        }
    }
}
