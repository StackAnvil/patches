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
package net.pistonmaster.stackanvil.camera;

import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

import java.util.HashSet;
import java.util.List;

/** Follow-camera instances and attachment generations, independent of position-blend commands. */
public record FollowState(long sequence, long epoch, long positionSequence, long activePreset,
                                long attachmentSequence, Long actorUniqueId, float playerOriginOffset, List<Preset> presets) {

    public static final int MAX_PRESETS = 4096;
    public FollowState {
        if (sequence < 0 || epoch < 0 || positionSequence < 0 || activePreset < -1 || attachmentSequence < 0
                || !Float.isFinite(playerOriginOffset) || presets.size() > MAX_PRESETS) {
            throw new IllegalArgumentException("Invalid camera follow state");
        }
        presets = List.copyOf(presets);
        final var ids = new HashSet<Long>();
        for (final var preset : presets) {
            if (!ids.add(preset.id)) {
                throw new IllegalArgumentException("Duplicate follow preset");
            }
        }
        if (activePreset >= 0 && !ids.contains(activePreset)) {
            throw new IllegalArgumentException("Missing active follow preset");
        }
    }

    public record Preset(long id, long rotationSequence, float radius, float pitch, float yaw, float viewX, float viewY,
                         Vector entityOffset, float minYaw, float maxYaw, boolean fixed) {
        public Preset {
            if (id < 0 || rotationSequence < 0 || !Float.isFinite(radius) || radius < 0 || !Float.isFinite(pitch) || !Float.isFinite(yaw)
                    || !Float.isFinite(viewX) || !Float.isFinite(viewY) || entityOffset == null || !Float.isFinite(minYaw) || !Float.isFinite(maxYaw) || minYaw > maxYaw) {
                throw new IllegalArgumentException("Invalid camera follow preset");
            }
        }
    }

}
