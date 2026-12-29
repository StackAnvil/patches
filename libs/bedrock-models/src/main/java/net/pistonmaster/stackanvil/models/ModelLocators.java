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
import org.joml.Vector3f;

public final class ModelLocators {

    private ModelLocators() {
    }

    public static void validate(float x, float y, float z) {
        var vector = new Vector3f(x, y, z);
        if (!vector.isFinite() || Math.max(Math.max(Math.abs(x), Math.abs(y)), Math.abs(z)) > 100000)
            throw new IllegalArgumentException("Model locator exceeds coordinate limits");
    }

    public static <T> void add(Map<String, T> locators, String name, T locator) {
        if (name.length() > 512 || locators.size() >= 4096 || locators.putIfAbsent(name, locator) != null)
            throw new IllegalArgumentException("Invalid or ambiguous model locator");
    }
}
