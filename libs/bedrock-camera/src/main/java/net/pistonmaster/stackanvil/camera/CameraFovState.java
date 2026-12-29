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

/** A resolved FOV transition and, for live delivery, the command that changed it. */
public record CameraFovState(long sequence, float elapsed, Transition transition, Command command) {

    public static final String CHANNEL = "viabedrock:camera_fov";
    public static final float DEGREES_TO_RADIANS = .017453292F;
    public CameraFovState {
        if (sequence < 0 || !Float.isFinite(elapsed) || elapsed < 0 || transition == null) {
            throw new IllegalArgumentException("Invalid camera FOV state");
        }
    }

    /** Core retains the unresolved local projection, without substituting a fixed FOV. */
    public record Value(float localFactor, float radians) {
        public static final Value LOCAL = new Value(1, 0);

        public Value {
            if (!Float.isFinite(localFactor) || !Float.isFinite(radians)) {
                throw new IllegalArgumentException("Invalid camera FOV value");
            }
        }

        public static Value constant(final float radians) {
            return new Value(0, radians);
        }

        public float resolve(final float localRadians) {
            return this.localFactor * localRadians + this.radians;
        }

        public Value resolveLocal(final float localRadians) {
            return constant(this.resolve(localRadians));
        }

        public Value interpolate(final Value target, final float factor) {
            return new Value((target.localFactor - this.localFactor) * factor + this.localFactor,
                    (target.radians - this.radians) * factor + this.radians);
        }
    }

    public record Command(float value, float duration, CameraEase ease, boolean clear) {
        public Command {
            if (!Float.isFinite(value) || !Float.isFinite(duration) || ease == null) {
                throw new IllegalArgumentException("Invalid camera FOV command");
            }
            value = Math.clamp(value, 30, 110);
        }
    }

    public record Transition(boolean active, boolean easing, boolean clear, Value start, Value target,
                             Value current, float progress, float duration, CameraEase ease) {
        public static final Transition EMPTY = new Transition(false, false, false, Value.LOCAL,
                Value.LOCAL, Value.LOCAL, 0, 0, CameraEase.LINEAR);

        public Transition {
            if (start == null || target == null || current == null || ease == null
                    || !Float.isFinite(progress) || progress < 0 || progress > 1
                    || !Float.isFinite(duration)) {
                throw new IllegalArgumentException("Invalid camera FOV transition");
            }
        }

        public Transition resolveLocal(final float localRadians) {
            return new Transition(this.active, this.easing, this.clear, this.start.resolveLocal(localRadians),
                    this.target.resolveLocal(localRadians), this.current.resolveLocal(localRadians),
                    this.progress, this.duration, this.ease);
        }
    }

}
