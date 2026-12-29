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

/** Native terrain neighborhood selection, independent of the client renderer and world storage. */
public final class CustomBlockFaceLighting {

    private static final float CELL_BIAS = 0.01F;

    private CustomBlockFaceLighting() {
    }

    /** Apply authored emission only to block light. Emission does not create skylight. */
    public static int withBlockEmission(final int light, final int emission) {
        return (light & 0xFF0000) | Math.max(light & 0xFF, Math.clamp(emission, 0, 15) << 4);
    }

    /**
     * Native classic terrain uses the per-vertex sampler of callback 0x146acea60 when the material has an AO
     * exponent and the first/third vertex diagonal squared is at most 3.515625. Other faces use {@link #faceLight}.
     */
    public static boolean perVertex(final CustomBlockLighting material, final float[][] positions) {
        final float x = positions[0][0] - positions[2][0];
        final float y = positions[0][1] - positions[2][1];
        final float z = positions[0][2] - positions[2][2];
        return material.ambientOcclusion() != 0F && x * x + y * y + z * z <= 3.515625F;
    }

    /**
     * Sample each actual vertex like the native per-vertex callback. The cache cell is the floor of the
     * centroid biased 0.01 along the normal. Its 3x3x3 neighborhood records AO, light and two masks: cells
     * without light (opaque or unreachable) and cells skipped entirely. Each vertex then weights the cache
     * center and the reachable neighbors within radius 1.5 on the normal's side of the vertex by
     * 1 / (distance^2 + 0.001) and keeps the per-channel light maximum.
     */
    public static Vertex[] sampleVertices(final float[][] positions, final float[] normal, final Neighborhood neighborhood) {
        final int ox = (int) Math.floor(center(positions, normal, 0));
        final int oy = (int) Math.floor(center(positions, normal, 1));
        final int oz = (int) Math.floor(center(positions, normal, 2));
        final Cache cache = Cache.build(ox, oy, oz, neighborhood);
        final Vertex[] vertices = new Vertex[4];
        for (int i = 0; i < 4; i++) {
            vertices[i] = cache.vertex(ox, oy, oz, positions[i], normal);
        }
        return vertices;
    }

    /**
     * Light a face that fails {@link #perVertex} like the fallback branch of native callback 0x146acea60.
     * The whole face gets one light: the per-channel maximum of the cache cell and the next cell along the
     * normal. The callback writes AO 1 to all four vertices of such a face.
     */
    public static int faceLight(final float[][] positions, final float[] normal, final Neighborhood neighborhood) {
        final float x = center(positions, normal, 0);
        final float y = center(positions, normal, 1);
        final float z = center(positions, normal, 2);
        final Sample cell = neighborhood.sample((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        final Sample next = neighborhood.sample((int) Math.floor(normal[0] + x), (int) Math.floor(normal[1] + y), (int) Math.floor(normal[2] + z));
        return CustomBlockLighting.maximumLight(cell.light(), next.light(), 0, 0);
    }

    /** Face centroid biased along the normal; its floor is the native cache cell. */
    private static float center(final float[][] positions, final float[] normal, final int axis) {
        return normal[axis] * CELL_BIAS + (positions[0][axis] + positions[1][axis] + positions[2][axis] + positions[3][axis]) * 0.25F;
    }

    /** One sampled vertex: Java-packed light and the AO value before the material exponent. */
    public record Vertex(int light, float ambient) {
    }

    private record Cache(int lightMask, int skipMask, int[] lights, float[] ambient) {

        // Neighbor offsets from cache origin - 1 and the faces/edges each one is reached through.
        private static final int[][] OFFSETS = {
            {0, 1, 1}, {1, 1, 0}, {1, 0, 1}, {1, 2, 1}, {1, 1, 2}, {2, 1, 1}, {0, 1, 0}, {0, 0, 1}, {0, 2, 1},
            {0, 1, 2}, {1, 0, 0}, {1, 2, 0}, {1, 0, 2}, {1, 2, 2}, {2, 1, 0}, {2, 0, 1}, {2, 2, 1}, {2, 1, 2},
            {0, 0, 0}, {0, 2, 0}, {0, 0, 2}, {0, 2, 2}, {2, 0, 0}, {2, 2, 0}, {2, 0, 2}, {2, 2, 2}
        };
        private static final int[] DEPENDENCIES = {
            0x1, 0x1, 0x1, 0x1, 0x1, 0x1, 0x6, 0xA, 0x12, 0x22, 0xC, 0x14, 0x28, 0x30, 0x44, 0x48, 0x50, 0x60,
            0x980, 0x1280, 0x2500, 0x4600, 0x188, 0x290, 0x520, 0x640
        };
        private static final float NORMAL_BIAS = 0.45F;
        private static final float CENTER_WEIGHT = Float.intBitsToFloat(0x3FAA707E);
        private static final float RADIUS_SQUARED = 2.25F;
        private static final float WEIGHT_EPSILON = 0.001F;

        /** Cache builder 0x146acfe0d: neighbors behind opaque cells on every path are skipped. */
        private static Cache build(final int ox, final int oy, final int oz, final Neighborhood neighborhood) {
            final int[] lights = new int[27];
            final float[] ambient = new float[27];
            final Sample center = neighborhood.sample(ox, oy, oz);
            ambient[0] = center.ambient();
            if (center.opaque()) {
                return new Cache(0xFFFFFFFF, 0xFFFFFFFE, lights, ambient);
            }
            lights[0] = center.light();
            int lightMask = 0;
            int skipMask = 0;
            for (int i = 0; i < OFFSETS.length; i++) {
                final int bit = 1 << (i + 1);
                if ((DEPENDENCIES[i] & ~lightMask) == 0) {
                    skipMask |= bit;
                    lightMask |= bit;
                    continue;
                }
                final Sample sample = neighborhood.sample(ox - 1 + OFFSETS[i][0], oy - 1 + OFFSETS[i][1], oz - 1 + OFFSETS[i][2]);
                ambient[i + 1] = sample.ambient();
                if (sample.opaque()) {
                    lightMask |= bit;
                } else {
                    lights[i + 1] = sample.light();
                }
            }
            return new Cache(lightMask, skipMask, lights, ambient);
        }

        /** Vertex loop 0x146ad01a5..0x146ad0384, with its float operation order. */
        private Vertex vertex(final int ox, final int oy, final int oz, final float[] position, final float[] normal) {
            final float px = position[0];
            final float py = position[1];
            final float pz = position[2];
            final float nx = normal[0];
            final float ny = normal[1];
            final float nz = normal[2];
            final float bx = nx * NORMAL_BIAS;
            final float by = ny * NORMAL_BIAS;
            final float bz = nz * NORMAL_BIAS;
            int skip = this.skipMask;
            int light = 0;
            float total = 0F;
            float weights = 0F;
            if ((skip & 1) == 0 && 0F <= ((((oz + 0.5F) - pz) + bz) * nz + (((ox + 0.5F) - px) + bx) * nx) + (((oy + 0.5F) - py) + by) * ny) {
                if ((this.lightMask & 1) == 0) {
                    light = this.lights[0];
                }
                total = this.ambient[0] * CENTER_WEIGHT + 0F;
                weights = CENTER_WEIGHT;
            }
            for (int i = 0; i < OFFSETS.length; i++) {
                final int bit = 1 << (i + 1);
                if ((skip & bit) != 0) {
                    continue;
                }
                if ((DEPENDENCIES[i] & ~skip) != 0) {
                    final float dy = ((float) (OFFSETS[i][1] + oy - 1) + 0.5F) - py;
                    final float dz = ((float) (OFFSETS[i][2] + oz - 1) + 0.5F) - pz;
                    final float dx = ((float) (OFFSETS[i][0] + ox - 1) + 0.5F) - px;
                    final float distance = dz * dz + dx * dx + dy * dy;
                    if (distance <= RADIUS_SQUARED) {
                        if (0F <= ((dz + bz) * nz + (dx + bx) * nx) + (dy + by) * ny) {
                            if ((this.lightMask & bit) == 0) {
                                light = CustomBlockLighting.maximumLight(light, this.lights[i + 1], 0, 0);
                            }
                            final float weight = 1F / (distance + WEIGHT_EPSILON);
                            weights += weight;
                            total += weight * this.ambient[i + 1];
                        }
                        continue;
                    }
                }
                skip |= bit;
            }
            final float ambient = weights != 0F ? total / weights : 0F;
            return new Vertex(light, Math.min(Math.max(ambient, 0F), 1F));
        }
    }

    @FunctionalInterface
    public interface Neighborhood {
        Sample sample(int x, int y, int z);
    }

    /** Opaque cells give no light to per-vertex samples; ambient brightness is a separate native property. */
    public record Sample(int light, float ambient, boolean opaque) {
    }

}
