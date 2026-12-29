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

package net.pistonmaster.stackanvil.maps;

import java.util.ArrayList;
import java.util.List;

public final class MapIcons {

    private MapIcons() {
    }

    public static final String ATLAS = "textures/map/map_icons";
    private static final List<String> STRUCTURES = List.of("village_desert", "village_plains", "village_savanna",
        "village_snowy", "village_taiga", "jungle_temple", "swamp_hut", "trial_chambers", "abandoned_camp",
        "ancient_city", "mineshaft", "desert_pyramid", "warm_ocean_ruins");

    public static Region region(final int type) {
        if (type >= 0 && type < 16) {
            final float u = (type & 3) / 4F;
            final float v = (type >> 2) / 4F;
            return new Region(ATLAS, u, v, u + 0.25F, v + 0.25F);
        }
        if (type >= 17 && type < 17 + STRUCTURES.size()) {
            return new Region("textures/map/" + STRUCTURES.get(type - 17), 0, 0, 1, 1);
        }
        return null;
    }

    public static List<String> paths() {
        final List<String> paths = new ArrayList<>();
        paths.add(ATLAS);
        for (final String structure : STRUCTURES) paths.add("textures/map/" + structure);
        return paths;
    }

    public record Region(String path, float u0, float v0, float u1, float v1) {}
}
