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

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.joml.Matrix4f;

public final class BoneMatrices {

    private BoneMatrices() {
    }

    @FunctionalInterface
    public interface LocalPose<T> {
        void apply(Matrix4f parent, T bone);
    }

    /** Resolve the ancestor chain once per frame, stopping at an explicitly bound bone. */
    public static <T> Matrix4f global(T part, Map<T, T> parents, Map<T, Matrix4f> bound,
                                      Map<T, Matrix4f> cache, LocalPose<T> pose) {
        Matrix4f cached = cache.get(part);
        if (cached != null) return cached;
        Matrix4f fixed = bound.get(part);
        T parent = parents.get(part);
        Matrix4f result;
        if (fixed != null) {
            result = new Matrix4f(fixed);
        } else {
            result = parent == null ? new Matrix4f() : new Matrix4f(global(parent, parents, bound, cache, pose));
            pose.apply(result, part);
        }
        cache.put(part, result);
        return result;
    }

    public static <T> Map<String, Matrix4f> deformations(Map<String, T> parts, Map<T, Matrix4f> bind, Function<T, Matrix4f> current) {
        Map<String, Matrix4f> result = new HashMap<>();
        parts.forEach((name, part) -> result.put(name, new Matrix4f(current.apply(part)).mul(new Matrix4f(bind.get(part)).invert())));
        return Map.copyOf(result);
    }

    public static <T> void bind(Map<String, T> parts, Map<String, Matrix4f> deformations,
                                Map<T, Matrix4f> original, Map<T, Matrix4f> destination) {
        parts.forEach((name, part) -> {
            Matrix4f deformation = deformations.get(name);
            if (deformation != null) destination.put(part, new Matrix4f(deformation).mul(original.get(part)));
        });
    }
}
