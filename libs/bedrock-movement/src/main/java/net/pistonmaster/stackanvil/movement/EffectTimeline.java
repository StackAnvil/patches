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

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.IntPredicate;

/** Client frame clock, local effect prediction and server confirmations. */
public class EffectTimeline {

    private enum MovementEffectType {
        GLIDE_BOOST(0), DOLPHIN_BOOST(1), GEYSER_BOOST(2);

        private final int value;

        MovementEffectType(final int value) {
            this.value = value;
        }

        static MovementEffectType getByValue(final int value) {
            return switch (value) {
                case 0 -> GLIDE_BOOST;
                case 1 -> DOLPHIN_BOOST;
                case 2 -> GEYSER_BOOST;
                default -> null;
            };
        }
    }

    private long completedFrame = -1;
    private final Map<Integer, Map<MovementEffectType, EffectState>> effects = new HashMap<>();
    private final SequencedMap<Long, Frame> history = new LinkedHashMap<>();
    private final List<Command> pending = new ArrayList<>();
    private final Set<Integer> movementMasks = new HashSet<>();
    /** Every actor any retained frame names, so pruning walks the frames only after one of them leaves. */
    private final Set<Integer> framedActors = new HashSet<>();
    private Frame capturing;

    /** Open the input record before local world and player simulation. Repeated calls do not replace it. */
    public void beginFrame() {
        if (this.capturing != null) {
            return;
        }
        this.capturing = new Frame(this.completedFrame + 1);
        this.history.put(this.capturing.id, this.capturing);
        this.effects.forEach((entityId, states) -> {
            final Map<MovementEffectType, EffectSnapshot> snapshot = new EnumMap<>(MovementEffectType.class);
            states.forEach((type, state) -> snapshot.put(type, new EffectSnapshot(state.effect, state.predictedFrame,
                    state.remainingAt(this.completedFrame), state.presentAt(this.completedFrame))));
            this.capturing.effects.put(entityId, snapshot);
            this.framedActors.add(entityId);
        });
        for (Command command : this.pending) {
            this.enqueue(this.capturing, command, true);
        }
        this.pending.clear();
        if (this.history.size() > 1000) {
            this.history.pollFirstEntry();
        }
    }

    public long frameId() {
        return this.completedFrame + 1;
    }

    /** Immutable values for one actor; command and frame ownership remain in this timeline. */
    public EffectValues captureValues(final int entityId) {
        return new EffectValues(this.effects.getOrDefault(entityId, Map.of()));
    }

    public void restoreValues(final int entityId, final EffectValues snapshot) {
        final Map<MovementEffectType, EffectState> restored = new EnumMap<>(MovementEffectType.class);
        restored.putAll(snapshot.values);
        this.effects.put(entityId, restored);
    }

    public long pendingPhysicalFrame(final IntPredicate predictedActor) {
        // Runs every client tick over up to 1000 frames, and most ticks have no masked actor at all.
        if (this.movementMasks.isEmpty()) {
            return -1;
        }
        for (Frame frame : this.history.values()) {
            for (int id : frame.dirtyActors) {
                if (predictedActor.test(id) && this.movementMasks.contains(id)) {
                    return frame.id;
                }
            }
        }
        return -1;
    }

    /** Called after restored snapshots and between-frame writes, before the recorded physical input. */
    public void applyPhysicalCommands(final long frameId, final IntPredicate predictedActor) {
        final Frame frame = this.history.get(frameId);
        if (frame == null) {
            return;
        }
        for (int entityId : Set.copyOf(this.effects.keySet())) {
            if (!predictedActor.test(entityId)) {
                continue;
            }
            final Map<MovementEffectType, EffectSnapshot> snapshot = new EnumMap<>(MovementEffectType.class);
            this.effects.get(entityId).forEach((type, value) -> snapshot.put(type,
                    new EffectSnapshot(value.effect, value.predictedFrame, value.remainingAt(frameId - 1), value.presentAt(frameId - 1))));
            frame.effects.put(entityId, snapshot);
            this.framedActors.add(entityId);
        }
        frame.inputs.removeIf(input -> predictedActor.test(input.entityId()));
        for (Command command : frame.commands) {
            final TimedEffect effect = command.effect;
            if (!predictedActor.test(effect.entityId())) {
                continue;
            }
            this.effects.computeIfAbsent(effect.entityId(), ignored -> new EnumMap<>(MovementEffectType.class))
                    .put(MovementEffectType.getByValue(effect.type()),
                            new ReplayValue(effect, -1, effect.duration() < -1 ? 0 : effect.duration(), true).snapshot(frameId - 1));
        }
    }

    public void finishPhysicalReplay(final IntPredicate predictedActor) {
        this.movementMasks.removeIf(predictedActor::test);
        this.history.values().forEach(frame -> frame.dirtyActors.removeIf(predictedActor::test));
    }

    public long completeFrame() {
        this.capturing = null;
        return ++this.completedFrame;
    }

    public void accept(final TimedEffect effect) {
        final MovementEffectType type = MovementEffectType.getByValue(effect.type());
        if (type == null) {
            return;
        }
        if (effect.inputFrame() >= 0) {
            final long age = effect.inputTick() - effect.historyStartTick();
            if (Long.compareUnsigned(age, effect.inputFrame()) <= 0) {
                final long oldestFrame = effect.inputFrame() - age;
                while (!this.history.isEmpty() && this.history.firstEntry().getKey() < oldestFrame) {
                    this.history.pollFirstEntry();
                }
            }
        }
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.computeIfAbsent(effect.entityId(), ignored -> new EnumMap<>(MovementEffectType.class));
        final EffectState previous = actorEffects.get(type);
        final EffectState incoming = this.state(effect, -1);
        final boolean knownIncomingState = effect.hasTiming();
        final boolean forced = previous != null && knownIncomingState
                && previous.activeAt(this.completedFrame) != incoming.activeAt(this.completedFrame);
        // Native commands clear their ordering timestamp after application. Only local prediction
        // can retain a newer timestamp; an active/inactive transition forces application regardless.
        if (previous == null || previous.predictedFrame() < 0 || !previous.activeAt(this.completedFrame)
                || effect.clientFrame() >= previous.predictedFrame()
                || effect.inputFrame() >= previous.predictedFrame()
                    && Long.compareUnsigned(effect.serverTick(), effect.inputTick()) >= 0
                || forced) {
            actorEffects.put(type, incoming);
        }
        // Native command masks compare marker presence, including the zero-duration marker,
        // with incoming activity. The command remains queued even when its immediate write is ignored.
        this.schedule(new Command(effect, (previous != null && previous.presentAt(this.completedFrame))
                != incoming.activeAt(this.completedFrame)));
    }

    public boolean hasGlideBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.GLIDE_BOOST);
    }

    public boolean hasGlideBoost(final int entityId, final long completedFrame) {
        final EffectState state = this.effects.getOrDefault(entityId, Map.of()).get(MovementEffectType.GLIDE_BOOST);
        return state != null && state.activeAt(completedFrame);
    }

    public boolean hasDolphinBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.DOLPHIN_BOOST);
    }

    public boolean hasDolphinBoost(final int entityId, final long completedFrame) {
        final EffectState state = this.effects.getOrDefault(entityId, Map.of()).get(MovementEffectType.DOLPHIN_BOOST);
        return state != null && state.activeAt(completedFrame);
    }

    /** Native SwimSpeedMultiplier uses marker presence, including the final zero-duration frame. */
    public float swimSpeedMultiplier(final int entityId, final boolean swimming, final long completedFrame) {
        final EffectState state = this.effects.getOrDefault(entityId, Map.of()).get(MovementEffectType.DOLPHIN_BOOST);
        return swimming && state != null && state.presentAt(completedFrame) ? 2F : 1F;
    }

    public boolean hasGeyserBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.GEYSER_BOOST);
    }

    public boolean hasGeyserBoost(final int entityId, final long completedFrame) {
        final EffectState state = this.effects.getOrDefault(entityId, Map.of()).get(MovementEffectType.GEYSER_BOOST);
        return state != null && state.activeAt(completedFrame);
    }

    /** The native sulfur ticker refreshes a 100-tick effect without shortening a longer active effect. */
    public void predictGeyserBoost(final int entityId) {
        this.predictGeyserBoost(entityId, this.completedFrame + 1);
    }

    public void predictGeyserBoost(final int entityId, final long frame) {
        final long completedFrame = frame - 1;
        final MovementEffectType type = MovementEffectType.GEYSER_BOOST;
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.computeIfAbsent(entityId, ignored -> new EnumMap<>(MovementEffectType.class));
        final EffectState state = actorEffects.get(type);
        final TimedEffect previous = state == null ? null : state.effect();
        if (state != null && state.activeAt(completedFrame)
                && (state.remainingAt(completedFrame) == -1 || state.remainingAt(completedFrame) > 100)) {
            return;
        }
        // Keep the wire tick as evidence, separately from the native local ordering timestamp.
        final TimedEffect admission = new TimedEffect(entityId, type.value, 100,
                previous == null ? 0 : previous.serverTick(), frame, 0, -1, 0);
        actorEffects.put(type, this.state(admission, frame, completedFrame));
        final Frame input = this.history.get(frame);
        if (input != null) {
            input.inputs.add(admission);
            this.framedActors.add(entityId);
        }
    }

    /**
     * Native admits a local glide boost when a rocket is used during a glide, before the server confirms it. Without a
     * confirmation it moves the 19 inputs from {@code frame}, the first input after the use. Its timestamp is the input
     * before, which carries the server's TimedEffect tick, so that confirmation replaces it at once with the
     * rocket's real duration.
     */
    public void predictGlideBoost(final int entityId, final long frame) {
        final long previousInput = frame - 1;
        final MovementEffectType type = MovementEffectType.GLIDE_BOOST;
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.computeIfAbsent(entityId, ignored -> new EnumMap<>(MovementEffectType.class));
        final EffectState state = actorEffects.get(type);
        // A replay applies the server command before repeating the rocket use for that input.
        if (state != null && confirmedGlide(state.effect, state.predictedFrame, previousInput)) {
            return;
        }
        final TimedEffect admission = new TimedEffect(entityId, type.value, 20,
                state == null ? 0 : state.effect().serverTick(), previousInput, 0, -1, 0);
        actorEffects.put(type, this.state(admission, previousInput, previousInput));
        final Frame input = this.history.get(frame);
        if (input != null) {
            input.inputs.add(admission);
            this.framedActors.add(entityId);
        }
    }

    private static boolean confirmedGlide(final TimedEffect effect, final long predictedFrame, final long input) {
        return input >= 0 && predictedFrame < 0 && effect.clientFrame() == input;
    }

    private EffectState state(final TimedEffect effect, final long predictedFrame) {
        return this.state(effect, predictedFrame, this.completedFrame);
    }

    private EffectState state(final TimedEffect effect, final long predictedFrame, final long completedFrame) {
        final long frame = predictedFrame < 0 ? Math.max(0, completedFrame) : completedFrame + 1;
        final int remaining = effect.remainingAt(frame);
        final long markerThrough = remaining == -1 ? Long.MAX_VALUE
                : frame + remaining - (predictedFrame < 0 ? 0 : 1);
        return new EffectState(effect, predictedFrame, markerThrough, -1, 0);
    }

    private void schedule(final Command command) {
        final TimedEffect effect = command.effect;
        if (effect.inputFrame() < 0 || this.history.isEmpty()) {
            return;
        }
        final long oldest = this.history.firstEntry().getKey();
        final long clock = effect.inputTick() + this.completedFrame - effect.inputFrame();
        final long tick = Long.compareUnsigned(effect.serverTick(), effect.historyStartTick()) < 0
                ? effect.historyStartTick() : effect.serverTick();
        final boolean future = Long.compareUnsigned(tick, clock) > 0;
        final long target;
        if (future) {
            target = this.completedFrame;
        } else {
            final long age = clock - tick;
            final long correctedFrame;
            if (tick == effect.serverTick() && effect.clientFrame() >= 0) {
                correctedFrame = Math.max(oldest, effect.clientFrame());
            } else if (Long.compareUnsigned(age, this.completedFrame - oldest) >= 0) {
                correctedFrame = oldest;
            } else {
                correctedFrame = this.completedFrame - age;
            }
            target = correctedFrame + 1;
        }
        final Frame frame = this.history.get(target);
        if (frame != null) {
            this.enqueue(frame, command, !future);
        } else if (target == this.completedFrame + 1) {
            this.pending.add(command);
        }
    }

    private void enqueue(final Frame frame, final Command command, final boolean dirty) {
        frame.commands.add(command);
        this.framedActors.add(command.effect.entityId());
        if (dirty) {
            frame.dirtyActors.add(command.effect.entityId());
        }
        if (command.forcesMovement) {
            this.movementMasks.add(command.effect.entityId());
        }
    }

    /** Replay mutable effect values in native command/input/countdown order, before current physics. */
    public void replayCorrections() {
        if (this.history.isEmpty()) {
            return;
        }
        for (int entityId : Set.copyOf(this.movementMasks)) {
            final Long dirty = this.history.values().stream().filter(frame -> frame.dirtyActors.contains(entityId))
                    .map(frame -> frame.id).findFirst().orElse(null);
            if (dirty == null) {
                continue;
            }
            final Map<MovementEffectType, EffectState> states = this.effects.computeIfAbsent(entityId, ignored -> new EnumMap<>(MovementEffectType.class));
            final Map<MovementEffectType, ReplayValue> values = new EnumMap<>(MovementEffectType.class);
            final Map<MovementEffectType, EffectSnapshot> restored = this.history.get(dirty).effects.get(entityId);
            if (restored != null) {
                restored.forEach((type, snapshot) -> values.put(type, snapshot.restore()));
            }
            for (Frame frame : this.history.values()) {
                if (frame.id < dirty) {
                    continue;
                }
                // Native replay refreshes subsequent snapshots before their commands and inputs.
                if (frame.id != dirty) {
                    final Map<MovementEffectType, EffectSnapshot> snapshot = new EnumMap<>(MovementEffectType.class);
                    values.forEach((type, value) -> snapshot.put(type, value.capture()));
                    frame.effects.put(entityId, snapshot);
                    this.framedActors.add(entityId);
                }
                for (Command command : frame.commands) {
                    if (command.effect.entityId() == entityId) {
                        final TimedEffect effect = command.effect;
                        values.put(MovementEffectType.getByValue(effect.type()), new ReplayValue(effect, -1,
                                effect.duration() < -1 ? 0 : effect.duration(), true));
                    }
                }
                for (TimedEffect input : frame.inputs) {
                    if (input.entityId() == entityId) {
                        // A local admission keeps its own timestamp, which can precede the frame that admitted it.
                        final MovementEffectType type = MovementEffectType.getByValue(input.type());
                        final ReplayValue current = values.get(type);
                        if (type == MovementEffectType.GLIDE_BOOST && current != null
                                && confirmedGlide(current.effect, current.predictedFrame, input.clientFrame())) {
                            continue;
                        }
                        values.put(type, new ReplayValue(input, input.clientFrame(), input.remainingAt(frame.id), true));
                    }
                }
                // An open frame still has to run physical movement, which consumes the duration
                // before countdown. Completed frames replay their original countdown now.
                if (frame.id <= this.completedFrame) {
                    values.values().forEach(ReplayValue::countdown);
                }
                frame.dirtyActors.remove(entityId);
            }
            states.clear();
            values.forEach((type, value) -> states.put(type, value.snapshot(this.completedFrame)));
            this.movementMasks.remove(entityId);
        }
    }

    private boolean hasEffect(final int entityId, final MovementEffectType type) {
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.get(entityId);
        final EffectState state = actorEffects == null ? null : actorEffects.get(type);
        return state != null && state.activeAt(this.completedFrame);
    }

    public void retainEntities(final IntPredicate present) {
        this.effects.keySet().removeIf(id -> !present.test(id));
        this.movementMasks.removeIf(id -> !present.test(id));
        this.pending.removeIf(command -> !present.test(command.effect.entityId()));
        // This runs every client tick, and walking up to 1000 frames is needed only after a framed actor leaves.
        final Set<Integer> departed = new HashSet<>();
        this.framedActors.removeIf(id -> !present.test(id) && departed.add(id));
        if (departed.isEmpty()) {
            return;
        }
        for (Frame frame : this.history.values()) {
            frame.effects.keySet().removeAll(departed);
            frame.commands.removeIf(command -> departed.contains(command.effect.entityId()));
            frame.inputs.removeIf(input -> departed.contains(input.entityId()));
            frame.dirtyActors.removeAll(departed);
        }
    }

    public void clear() {
        this.resetHistory();
        this.completedFrame = -1;
    }

    /** A replacement play listener discards actor state without reusing the connection's completed frame IDs. */
    public void resetHistory() {
        this.effects.clear();
        this.history.clear();
        this.pending.clear();
        this.movementMasks.clear();
        this.framedActors.clear();
        this.capturing = null;
    }

    public static final class EffectValues {

        private final Map<MovementEffectType, EffectState> values;

        private EffectValues(final Map<MovementEffectType, EffectState> values) {
            this.values = Map.copyOf(values);
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof EffectValues snapshot && this.values.equals(snapshot.values);
        }

        @Override
        public int hashCode() {
            return this.values.hashCode();
        }

    }

    private record EffectState(TimedEffect effect, long predictedFrame, long markerThroughFrame, long snapshotFrame, int remaining) {

        private int remainingAt(final long completedFrame) {
            if (this.snapshotFrame >= 0) {
                return this.remaining == -1 ? -1 : (int) Math.max(0, this.remaining - (completedFrame - this.snapshotFrame));
            }
            // Server snapshots describe the completed frame. Native movement consumes their
            // remaining duration before countdown. Local admission occurs in the next physics step.
            final long frame = this.predictedFrame < 0 ? Math.max(0, completedFrame) : completedFrame + 1;
            return this.effect.remainingAt(frame);
        }

        private boolean activeAt(final long completedFrame) {
            final int remaining = this.remainingAt(completedFrame);
            return remaining == -1 || remaining > 0;
        }

        private boolean presentAt(final long completedFrame) {
            return completedFrame <= this.markerThroughFrame;
        }
    }

    private record EffectSnapshot(TimedEffect effect, long predictedFrame, int remaining, boolean present) {

        private ReplayValue restore() {
            return new ReplayValue(this.effect, this.predictedFrame, this.remaining, this.present);
        }
    }

    private record Command(TimedEffect effect, boolean forcesMovement) {
    }

    private static final class Frame {
        private final long id;
        private final Map<Integer, Map<MovementEffectType, EffectSnapshot>> effects = new HashMap<>();
        private final List<Command> commands = new ArrayList<>();
        private final List<TimedEffect> inputs = new ArrayList<>();
        private final Set<Integer> dirtyActors = new HashSet<>();

        private Frame(final long id) {
            this.id = id;
        }
    }

    private static final class ReplayValue {
        private final TimedEffect effect;
        private final long predictedFrame;
        private int remaining;
        private boolean present;

        private ReplayValue(final TimedEffect effect, final long predictedFrame, final int remaining, final boolean present) {
            this.effect = effect;
            this.predictedFrame = predictedFrame;
            this.remaining = remaining;
            this.present = present;
        }

        private EffectSnapshot capture() {
            return new EffectSnapshot(this.effect, this.predictedFrame, this.remaining, this.present);
        }

        private void countdown() {
            if (this.remaining > 0) {
                this.remaining--;
            } else if (this.remaining == 0) {
                this.present = false;
            }
        }

        private EffectState snapshot(final long frame) {
            final long markerThrough = !this.present ? frame - 1 : this.remaining == -1 ? Long.MAX_VALUE : frame + this.remaining;
            return new EffectState(this.effect, this.predictedFrame, markerThrough, frame, this.remaining);
        }
    }

}
