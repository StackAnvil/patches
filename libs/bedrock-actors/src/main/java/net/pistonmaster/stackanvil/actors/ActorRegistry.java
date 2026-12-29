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
package net.pistonmaster.stackanvil.actors;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** One world of actor snapshots. Runtime and unique IDs may be reused after despawn. */
public final class ActorRegistry<T> {
    public record Identity(UUID lifetime, long runtimeId, Long uniqueId, boolean localPlayer) {}

    private final Map<UUID, T> actors = new HashMap<>();
    private final Map<Long, UUID> runtimeIds = new HashMap<>();
    private final Map<Long, UUID> uniqueIds = new HashMap<>();
    private final Function<T, Identity> identity;
    private final Consumer<UUID> retired;

    public ActorRegistry(Function<T, Identity> identity, Consumer<UUID> retired) {
        this.identity = identity;
        this.retired = retired;
    }

    public T put(UUID uuid, T snapshot) {
        Identity next = identity.apply(snapshot);
        T previous = actors.put(uuid, snapshot);
        if (previous != null) unlink(uuid, identity.apply(previous));
        claim(runtimeIds, next.runtimeId(), uuid);
        if (next.uniqueId() != null) claim(uniqueIds, next.uniqueId(), uuid);
        return previous;
    }

    private void claim(Map<Long, UUID> index, long id, UUID uuid) {
        UUID previous = index.put(id, uuid);
        if (previous != null && !previous.equals(uuid)) remove(previous);
    }

    private void unlink(UUID uuid, Identity id) {
        runtimeIds.remove(id.runtimeId(), uuid);
        if (id.uniqueId() != null) uniqueIds.remove(id.uniqueId(), uuid);
    }

    public void remove(UUID uuid, UUID lifetime) {
        T current = actors.get(uuid);
        if (current != null && identity.apply(current).lifetime().equals(lifetime)) remove(uuid);
    }

    private void remove(UUID uuid) {
        T previous = actors.remove(uuid);
        if (previous == null) return;
        unlink(uuid, identity.apply(previous));
        retired.accept(uuid);
    }

    public T get(UUID uuid) { return actors.get(uuid); }
    public UUID uuidByUniqueId(long id) { return uniqueIds.get(id); }
    public T getByRuntimeId(long id) { return get(runtimeIds.get(id)); }

    public T current(UUID uuid, UUID lifetime, boolean localPlayer) {
        T value = get(uuid);
        if (value == null) return null;
        Identity id = identity.apply(value);
        return id.localPlayer() == localPlayer && id.lifetime().equals(lifetime) ? value : null;
    }

    public void clear() {
        actors.clear();
        runtimeIds.clear();
        uniqueIds.clear();
    }
}
