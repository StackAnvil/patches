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

package net.pistonmaster.stackanvil.persona;

import java.io.IOException;

/** Native recipe side flags for owned, free, and built-in arms and legs. */
public enum LimbSide {
    BOTH("", 3),
    LEFT("l", 1),
    RIGHT("r", 2);

    private final String suffix;
    private final int mask;

    LimbSide(final String suffix, final int mask) {
        this.suffix = suffix;
        this.mask = mask;
    }

    public int mask() {
        return this.mask;
    }

    public static LimbSide fromRecipe(final String id) {
        return fromMask(PersonaStyle.sideMask(id));
    }

    public static boolean supportsSides(final String id) {
        if (id.endsWith("/")) return false;
        return switch (flags(id)) {
            case "", "l", "r", "f", "fl", "fr", "d", "dl", "dr" -> true;
            default -> false;
        };
    }

    public String recipe(final String id) throws IOException {
        if (!supportsSides(id)) throw new IOException("This limb piece has unknown recipe flags");
        final int separator = id.indexOf('/');
        final String base = separator < 0 ? id : id.substring(0, separator);
        final String flags = flags(id);
        final String source = flags.startsWith("f") ? "f" : flags.startsWith("d") ? "d" : "";
        final String suffix = source + this.suffix;
        return suffix.isEmpty() ? base : base + "/" + suffix;
    }

    private static String flags(final String id) {
        final int separator = id.indexOf('/');
        return separator < 0 ? "" : id.substring(separator + 1);
    }

    public String packetType(final String category) {
        final String limb = "persona_arms".equals(category) ? "Arm" : "Leg";
        return this == BOTH ? limb + "s" : (this == LEFT ? "Left" : "Right") + limb;
    }

    public static LimbSide fromMask(final int mask) {
        return mask == 1 ? LEFT : mask == 2 ? RIGHT : BOTH;
    }
}
