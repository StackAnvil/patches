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
package net.pistonmaster.stackanvil.models;

import org.junit.jupiter.api.Test;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.Map;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

final class BoneMatricesTest {
    @Test
    void boundParentReplacesOriginalHierarchyWithoutMutatingBinding() {
        var bound = new Matrix4f().translation(3, 4, 5);
        var result = BoneMatrices.global("hand", Map.of("hand", "arm"), Map.of("arm", bound),
                new HashMap<>(), (matrix, part) -> matrix.translate(1, 2, 3));
        assertEquals(new Vector3f(4, 6, 8), result.getTranslation(new Vector3f()));
        assertEquals(3F, bound.m30());
    }
}
