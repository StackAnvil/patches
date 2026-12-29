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

import net.pistonmaster.stackanvil.camera.CameraAvoidance;
import net.pistonmaster.stackanvil.camera.CameraFixedBoom;
import net.pistonmaster.stackanvil.camera.CameraOrbit;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.pistonmaster.stackanvil.camera.CameraPose.Quaternion;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongFunction;

/** Runs follow-camera instances independently of the active position blend. */
public class FollowRuntime {

    private final Map<Long, Instance> instances = new HashMap<>();
    private FollowState state;
    private UUID attachmentLifetime;

    public void accept(final FollowState next) {
        if (this.state != null && next.sequence() <= this.state.sequence()) {
            return;
        }
        if (this.state == null || next.epoch() != this.state.epoch()) {
            this.instances.clear();
            this.attachmentLifetime = null;
        }
        if (this.state == null || next.attachmentSequence() != this.state.attachmentSequence()) {
            this.attachmentLifetime = null;
            this.instances.values().forEach(instance -> instance.attachmentRetired = false);
        }
        final var ids = new HashSet<Long>();
        for (final var preset : next.presets()) {
            ids.add(preset.id());
            final var instance = this.instances.computeIfAbsent(preset.id(), id -> new Instance(preset));
            if (instance.preset.fixed() != preset.fixed()) {
                this.instances.put(preset.id(), new Instance(preset));
                continue;
            }
            if (!instance.preset.equals(preset) && !preset.fixed()) {
                final var target = instance.preset.rotationSequence() == preset.rotationSequence()
                        ? new CameraOrbit.Target(preset.radius(), instance.orbit.target().yaw(), instance.orbit.target().polar()) : target(preset);
                instance.orbit = new CameraOrbit(settings(preset), instance.orbit.state(), target);
            }
            instance.preset = preset;
        }
        this.instances.keySet().retainAll(ids);
        this.state = next;
    }

    public boolean input(final long positionSequence, final float pitchDelta, final float yawDelta) {
        if (this.state == null || this.state.positionSequence() != positionSequence) {
            return false;
        }
        final var active = this.instances.get(this.state.activePreset());
        if (active == null || active.preset.fixed()) {
            return false;
        }
        active.orbit.input(pitchDelta, yawDelta);
        return true;
    }

    public void advance(final float delta, final Actor localPlayer, final LongFunction<Actor> actors, final World world) {
        if (this.state == null) {
            return;
        }
        final boolean attached = this.state.actorUniqueId() != null;
        final Actor attachedActor = attached ? actors.apply(this.state.actorUniqueId()) : null;
        final boolean lost = attached && this.attachmentLifetime != null
                && (attachedActor == null || !this.attachmentLifetime.equals(attachedActor.lifetime));
        if (attached && attachedActor != null && this.attachmentLifetime == null) {
            this.attachmentLifetime = attachedActor.lifetime;
        }
        for (final var instance : this.instances.values()) {
            final var p = instance.preset;
            // Fixed-boom drops its failed weak attachment. Orbit retains its component and previous pose.
            if (lost && p.fixed()) {
                instance.attachmentRetired = true;
            }
            final boolean useAttachment = attached && !instance.attachmentRetired;
            final Actor actor = useAttachment ? attachedActor : localPlayer;
            if (actor == null || actor.sample == null || useAttachment && lost) {
                continue;
            }
            final Sample sample = actor.sample;
            final Vector origin = useAttachment ? sample.origin : sample.origin.add(new Vector(0, this.state.playerOriginOffset(), 0));
            final var localPoint = useAttachment ? sample.center.subtract(origin) : Vector.ZERO;
            final float attachmentYaw = p.fixed() ? CameraFixedBoom.attachmentYaw(p.yaw()) : sample.yaw;
            final Vector pivot = origin.add(attachment(localPoint, p.entityOffset(), attachmentYaw));
            final Vector position;
            if (p.fixed()) {
                position = pivot.add(CameraFixedBoom.offset(p.radius(), p.pitch(), p.yaw()));
            } else {
                instance.orbit.input(0, 0);
                position = instance.orbit.advance(delta, pivot, instance.renderedPosition != null ? instance.renderedPosition : pivot, Float.MAX_VALUE);
            }
            final Vector boom = position.subtract(pivot);
            final float squared = boom.x() * boom.x() + boom.y() * boom.y() + boom.z() * boom.z();
            if (squared < Math.ulp(1F)) {
                continue;
            }
            final Vector view = viewOffset(pivot, position, p.viewX(), p.viewY());
            final Vector target = position.add(view);
            final Vector shiftedPivot = pivot.add(view);
            final Vector direction = shiftedPivot.subtract(target);
            instance.orientation = CameraTargetTracker.lookAt(direction, instance.orientation);
            // The pinned camera definition's near plane supplies avoidance clearance.
            // Native samples the subject origin, then avoids around the pivot including its view offset.
            instance.renderedPosition = instance.avoidance.advance(delta, shiftedPivot, target, p.fixed() ? null : p.radius(), .025F,
                    world.insideSolidBlock(origin), null, world);
        }
    }

    public CameraPose active(final long positionSequence, final float fov, final int renderingMode) {
        if (this.state == null || this.state.positionSequence() != positionSequence) {
            return null;
        }
        final var active = this.instances.get(this.state.activePreset());
        return active == null ? null : active.pose(fov, renderingMode);
    }

    public void clear() {
        this.instances.clear();
        this.state = null;
        this.attachmentLifetime = null;
    }

    /** The native attachment matrix rotates the local point and entity offset together. */
    public static Vector attachment(final Vector point, final Vector offset, final float yaw) {
        final Vector local = point.add(offset);
        final float angle = yaw * -CameraPose.DEGREES;
        final float cosine = (float) Math.cos(angle);
        final float sine = (float) Math.sin(angle);
        return new Vector(local.x() * cosine + local.z() * sine, local.y() * ((1 - cosine) + cosine),
                local.z() * cosine - local.x() * sine);
    }

    public static Vector viewOffset(final Vector pivot, final Vector camera, final float x, final float y) {
        final Vector direction = pivot.subtract(camera);
        final float length = (float) Math.sqrt(direction.x() * direction.x() + direction.y() * direction.y() + direction.z() * direction.z());
        final float fx = direction.x() / length;
        final float fy = direction.y() / length;
        final float fz = direction.z() / length;
        final boolean vertical = Math.abs(Math.abs(fy) - 1) < Math.ulp(1F);
        final float rx = vertical ? 0 : -fz;
        final float ry = vertical ? fz : 0;
        final float rz = vertical ? -fy : fx;
        final float right = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        return new Vector(rx / right * x, ry / right * x + y, rz / right * x);
    }

    private static CameraOrbit.Settings settings(final FollowState.Preset p) {
        return CameraOrbit.Settings.followOrbit(p.minYaw(), p.maxYaw());
    }

    private static CameraOrbit.Target target(final FollowState.Preset p) {
        return new CameraOrbit.Target(p.radius(), p.yaw() * CameraPose.DEGREES, -(p.pitch() * CameraPose.DEGREES - CameraPose.PI * .5F));
    }

    /** Native actor identity stays available while its render entity or physical bounds are pending. */
    public record Actor(UUID lifetime, Sample sample) {
        public Actor {
            if (lifetime == null) {
                throw new IllegalArgumentException("Invalid follow actor");
            }
        }
    }

    /** Translated entity position and native physical center, sampled at the same render time. */
    public record Sample(Vector origin, Vector center, float yaw) {
        public Sample {
            if (origin == null || center == null || !Float.isFinite(yaw)) {
                throw new IllegalArgumentException("Invalid follow actor sample");
            }
        }
    }

    public interface World extends CameraAvoidance.Raycast {
        boolean insideSolidBlock(Vector subjectOrigin);
    }

    private static final class Instance {
        private FollowState.Preset preset;
        private CameraOrbit orbit;
        private final CameraAvoidance avoidance;
        private Vector renderedPosition;
        private Quaternion orientation;
        private boolean attachmentRetired;

        private CameraPose pose(final float fov, final int renderingMode) {
            return this.renderedPosition == null ? null : new CameraPose(this.renderedPosition, this.orientation, fov, renderingMode);
        }

        private Instance(final FollowState.Preset preset) {
            this.preset = preset;
            final var target = target(preset);
            this.orbit = preset.fixed() ? null : new CameraOrbit(settings(preset), new CameraOrbit.State(target.radius(), target.yaw(), target.polar(), 0, 0, 0), target);
            this.avoidance = new CameraAvoidance(CameraAvoidance.Settings.boom(), new CameraAvoidance.State(target.radius(), 0));
            this.orientation = CameraPose.fromDegrees(Vector.ZERO, preset.pitch(), preset.yaw() + 90, 0, 0).orientation();
        }
    }

}
