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
package net.pistonmaster.stackanvil.movement;

/** Native 1.26.51 accumulation and motion update for observed liquid flows. */
public final class FluidCurrent {

    public static final float WATER_STRENGTH = 0.014F;
    public static final float LAVA_STRENGTH = 0.0035F;

    private float x;
    private float y;
    private float z;

    public State snapshot() {
        return new State(this.x, this.y, this.z);
    }

    public void restore(final State state) {
        this.x = state.x();
        this.y = state.y();
        this.z = state.z();
    }

    public void reset() {
        this.x = this.y = this.z = 0F;
    }

    public void accumulate(final float x, final float y, final float z) {
        this.x += x;
        this.y += y;
        this.z += z;
    }

    public MotionVector apply(final MotionVector motion, final float strength) {
        // Preserve the instruction order, including the inner Y/X sum.
        final float squaredLength = this.z * this.z + (this.y * this.y + this.x * this.x);
        if (squaredLength <= 0F) {
            return motion;
        }
        final float length = (float) Math.sqrt(squaredLength);
        final boolean normalize = length >= 0.0001F;
        final float normalizedX = normalize ? this.x / length : 0F;
        final float normalizedY = normalize ? this.y / length : 0F;
        final float normalizedZ = normalize ? this.z / length : 0F;
        return new MotionVector(normalizedX * strength + motion.x(), normalizedY * strength + motion.y(), normalizedZ * strength + motion.z());
    }

    public record State(float x, float y, float z) {
    }

}
