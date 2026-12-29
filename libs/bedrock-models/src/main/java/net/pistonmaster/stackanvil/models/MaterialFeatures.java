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

package net.pistonmaster.stackanvil.models;

import java.util.Set;

public final class MaterialFeatures {

    private MaterialFeatures() {
    }

    public static boolean supported(Set<String> defines, boolean additive, boolean blend) {
        boolean multitexture = defines.contains("USE_MULTITEXTURE");
        boolean secondTexture = defines.contains("COLOR_SECOND_TEXTURE");
        boolean multiplicativeTint = defines.contains("MULTIPLICATIVE_TINT");
        boolean masked = defines.contains("MASKED_MULTITEXTURE");
        boolean glint = defines.contains("GLINT");
        boolean colorMask = defines.contains("USE_COLOR_MASK");
        if (defines.contains("MULTIPLICATIVE_TINT_COLOR") != multiplicativeTint) return false;
        if (secondTexture && !multitexture) return false;
        if (multitexture && (masked || glint || defines.contains("USE_EMISSIVE") || additive || blend)) {
            return false;
        }
        if (multiplicativeTint && (multitexture || secondTexture || !colorMask || masked || glint
                || defines.contains("USE_EMISSIVE") || additive)) {
            return false;
        }
        if (colorMask && (masked || glint || defines.contains("USE_EMISSIVE"))) return false;
        if (glint && (masked || defines.contains("USE_EMISSIVE"))) return false;
        if (masked && (!defines.contains("ALPHA_TEST") || defines.contains("USE_EMISSIVE"))) {
            return false;
        }
        if (additive && (masked || glint || colorMask || multitexture)) return false;
        if (blend && (masked || glint || defines.contains("USE_EMISSIVE") || multitexture)) return false;
        return true;
    }
}
