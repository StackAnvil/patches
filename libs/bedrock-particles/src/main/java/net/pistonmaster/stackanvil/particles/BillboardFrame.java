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

package net.pistonmaster.stackanvil.particles;

import org.joml.Vector3f;

public final class BillboardFrame {

    private BillboardFrame() {
    }

    public record Uv(float u0, float v0, float u1, float v1) {}

    public static Uv frame(float u, float v, float width, float height, float inverseWidth, float inverseHeight, boolean flipbook) {
        // Preserve the native order of scaling and addition for each kind of frame.
        float u0 = u * inverseWidth;
        float v0 = v * inverseHeight;
        float u1 = flipbook ? (width + u) * inverseWidth : width * inverseWidth + u0;
        float v1 = flipbook ? (height + v) * inverseHeight : height * inverseHeight + v0;
        return new Uv(u0, v0, u1, v1);
    }

    public static void faceVelocity(Vector3f previous, Vector3f velocity, float thresholdSquared) {
        if (velocity.lengthSquared() > thresholdSquared)
            previous.set(velocity).mul(1F / (float) Math.sqrt(velocity.lengthSquared()));
    }
}
