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
package net.pistonmaster.stackanvil.blocks;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable render and shape information for one reserved Java block state. */
public record CustomBlockVisual(String bedrockState, int javaState, String terrainTexture, String modelJson, String renderMethod,
                                List<Box> collisionBoxes, List<Box> selectionBoxes, boolean occluding, int lightEmission, int lightDampening, Map<String, String> textures, Map<String, String> textureRenderMethods, CustomBlockOffset randomOffset) {

    public CustomBlockVisual {
        Objects.requireNonNull(randomOffset, "randomOffset");
        collisionBoxes = List.copyOf(collisionBoxes);
        selectionBoxes = List.copyOf(selectionBoxes);
        textures = Map.copyOf(textures);
        textureRenderMethods = Map.copyOf(textureRenderMethods);
    }

    /** Block-local bounds in Java block units, after the Bedrock component transformation. */
    public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    }

}
