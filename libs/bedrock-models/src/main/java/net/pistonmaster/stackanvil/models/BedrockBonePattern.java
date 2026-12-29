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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Compiles visibility rules once, with a separate match for normalized humanoid bone names. */
public final class BedrockBonePattern {
    private final Pattern exact;
    private final Pattern humanoid;
    // Models have a fixed set of bone names, and visibility is checked for every bone on every frame.
    private final Map<String, Boolean> exactMatches = new ConcurrentHashMap<>();
    private final Map<String, Boolean> humanoidMatches = new ConcurrentHashMap<>();

    public BedrockBonePattern(final Pattern exact) {
        this.exact = exact;
        this.humanoid = Pattern.compile(exact.pattern(), exact.flags() | Pattern.CASE_INSENSITIVE);
    }

    public static BedrockBonePattern wildcard(final String pattern) {
        return new BedrockBonePattern(Pattern.compile(Pattern.quote(pattern).replace("*", "\\E.*\\Q")));
    }

    public Pattern exact() {
        return this.exact;
    }

    public boolean matches(final String bone, final boolean humanoidNames) {
        final Map<String, Boolean> matches = humanoidNames ? this.humanoidMatches : this.exactMatches;
        final Boolean cached = matches.get(bone);
        if (cached != null) return cached;
        final boolean matched = (humanoidNames ? this.humanoid : this.exact).matcher(bone).matches();
        matches.put(bone, matched);
        return matched;
    }
}
