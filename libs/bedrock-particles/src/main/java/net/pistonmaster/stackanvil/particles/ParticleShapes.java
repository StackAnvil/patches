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

import java.util.random.RandomGenerator;
import java.util.function.Supplier;

public final class ParticleShapes {
    private ParticleShapes() {}

    public enum Direction { CUSTOM, INWARDS, OUTWARDS }
    public record Sample(Vector3f position, Vector3f direction) {}

    /** Surface sampling restricts the supplied bounds to the selected face. */
    public static Sample box(final Vector3f min, final Vector3f max, final Vector3f dimensions,
                             boolean surface, Direction mode, Supplier<Vector3f> custom, RandomGenerator random) {
        final Vector3f center = new Vector3f((max.x - min.x) * .5F + min.x,
                (max.y - min.y) * .5F + min.y, (max.z - min.z) * .5F + min.z);
        if (surface) {
            final float areaX = dimensions.y * dimensions.z;
            final float areaXY = areaX + dimensions.x * dimensions.z;
            final float total = areaXY + dimensions.x * dimensions.y;
            if (total > Math.ulp(1F)) {
                final float face = total * random.nextFloat();
                final int axis = face < areaX ? 0 : face < areaXY ? 1 : 2;
                if (random.nextBoolean()) min.setComponent(axis, max.get(axis));
                else max.setComponent(axis, min.get(axis));
            }
        }
        final Vector3f position = new Vector3f((max.x - min.x) * random.nextFloat() + min.x,
                (max.y - min.y) * random.nextFloat() + min.y, (max.z - min.z) * random.nextFloat() + min.z);
        final Vector3f direction = switch (mode) {
            case INWARDS -> center.sub(position);
            case OUTWARDS -> new Vector3f(position).sub(center);
            case CUSTOM -> custom.get();
        };
        return new Sample(position, normalize(direction));
    }

    public static Sample rounded(Vector3f position, Supplier<Vector3f> discNormal, Supplier<Float> size,
                                 boolean surface, Direction mode, Supplier<Vector3f> custom, RandomGenerator random) {
        final Vector3f direction = new Vector3f((random.nextFloat() + 0F) - random.nextFloat(),
                (random.nextFloat() + 0F) - random.nextFloat(), (random.nextFloat() + 0F) - random.nextFloat());
        if (discNormal != null) {
            final Vector3f normal = normalize(discNormal.get());
            final float projection = direction.x * normal.x + direction.y * normal.y + direction.z * normal.z;
            direction.set(direction.x - projection * normal.x, direction.y - normal.y * projection,
                    direction.z - normal.z * projection);
        }
        normalize(direction);
        if (direction.x == 0 && direction.y == 0 && direction.z == 0) direction.set(1, 0, 0);
        float radius = size.get();
        if (!surface) radius *= (random.nextFloat() * .5F + .5F) - random.nextFloat() * .5F;
        position.set(radius * direction.x + position.x, radius * direction.y + position.y, radius * direction.z + position.z);
        return new Sample(position, switch (mode) {
            case INWARDS -> direction.negate();
            case OUTWARDS -> direction;
            // The rounded samplers retain authored magnitudes; the box and point samplers normalize them.
            case CUSTOM -> custom.get();
        });
    }

    public static Vector3f normalize(final Vector3f value) {
        final float length = (float) Math.sqrt(value.x * value.x + value.y * value.y + value.z * value.z);
        return length < 1.0E-4F ? value.set(0, 0, 0) : value.set(value.x / length, value.y / length, value.z / length);
    }
}
