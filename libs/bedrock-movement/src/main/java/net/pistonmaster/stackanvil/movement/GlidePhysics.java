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

/** Glide acceleration and drag for a sampled look direction and pitch. */
public final class GlidePhysics {
    private GlidePhysics() { }

    public static MotionVector calculate(final MotionVector motion, final float lookX, final float lookY, final float lookZ,
                                         final float radians, final float sine, final float cosine,
                                         final boolean slowFalling, final boolean glideBoost) {
        final float horizontalLookSquared = lookX * lookX + lookZ * lookZ;
        final float horizontalLook = (float) Math.sqrt(horizontalLookSquared);
        final float horizontalSpeed = (float) Math.sqrt(motion.x() * motion.x() + motion.z() * motion.z());
        final float lift = Math.min(1F, (float) Math.sqrt(lookY * lookY + lookX * lookX + lookZ * lookZ) / 0.4F) * cosine * cosine;
        float x = motion.x();
        float y = motion.y() - (0.75F * lift - 1F) * (slowFalling ? -0.01F : -0.08F);
        float z = motion.z();
        if (horizontalLookSquared > 0F && y < 0F) {
            // Native multiplies the vertical speed before lift; reversing these
            // float operations changes the result even with confirmed rocket boosts.
            final float descent = lift * (-0.1F * y);
            x += lookX * descent / horizontalLook;
            y += descent;
            z += lookZ * descent / horizontalLook;
        }
        if (radians < 0F) {
            final float ascent = sine * horizontalSpeed * -0.04F;
            x -= ascent * lookX / horizontalLook;
            y += 3.2F * ascent;
            z -= ascent * lookZ / horizontalLook;
        }
        if (horizontalLookSquared > 0F) {
            x += (lookX / horizontalLook * horizontalSpeed - x) * 0.1F;
            z += (lookZ / horizontalLook * horizontalSpeed - z) * 0.1F;
        }
        if (glideBoost) {
            // Native sums the complete impulse before adding the entering motion.
            x += (1.5F * lookX - x) * 0.5F + lookX * 0.1F;
            y += (lookY * 1.5F - y) * 0.5F + lookY * 0.1F;
            z += (lookZ * 1.5F - z) * 0.5F + lookZ * 0.1F;
        }
        return new MotionVector(x * 0.99F, y * 0.98F, z * 0.99F);
    }

}
