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

package net.pistonmaster.stackanvil.actors;

public final class ActorQueries {

    private ActorQueries() {
    }

    public static float nativeHealth(final float health) {
        return health <= 0F ? 0F : (float) Math.ceil(health);
    }

    public static float wolfTailAngle(boolean angry, boolean tamed, final float health, final float maxHealth) {
        if (angry) return 1.5393804F;
        if (tamed) return (health / maxHealth * 0.4F + 0.15F) * (float) Math.PI;
        return (float) Math.PI / 5F;
    }

    public static float kineticHitTicks(final long lastHit, final long gameTime) {
        return lastHit < 0L ? -1F : gameTime - lastHit;
    }

    public static float groundSpeed(double dx, double dy, double dz) {
        final float x = (float) dx * 20F, y = (float) dy * 20F, z = (float) dz * 20F;
        return (float) Math.sqrt(z * z + (y * y + x * x));
    }
}
