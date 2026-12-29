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

package net.pistonmaster.stackanvil.emotes;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

public final class EmoteWheel {
    private UUID[] slots;
    private UUID[] advertised;
    private long availableAt;
    private boolean cooling;

    public EmoteWheel(final List<String> wheel) {
        this.equip(wheel);
    }

    public void equip(final List<String> wheel) {
        this.slots = wheelIds(wheel);
    }

    public UUID id(final int slot) {
        return this.slots[slot];
    }

    public void resetConnection() {
        this.advertised = null;
        this.cooling = false;
    }

    public boolean tryPlay(final int slot, final long now, final long cooldown) {
        if (cooldown < 0) throw new IllegalArgumentException("Negative cooldown");
        if (this.id(slot) == null || this.cooling && now - this.availableAt < 0) return false;
        this.availableAt = now + cooldown;
        this.cooling = cooldown > 0;
        return true;
    }

    public void advertise(final IntPredicate ready, final Consumer<List<UUID>> send) {
        final UUID[] ids = IntStream.range(0, this.slots.length)
                .filter(slot -> this.slots[slot] != null && ready.test(slot))
                .mapToObj(this::id).distinct().toArray(UUID[]::new);
        if (Arrays.equals(this.advertised, ids) || this.advertised == null && ids.length == 0) return;
        send.accept(List.of(ids));
        this.advertised = ids;
    }

    public static UUID[] wheelIds(final List<String> wheel) {
        final UUID[] ids = new UUID[4];
        for (int slot = 0; slot < ids.length && slot < wheel.size(); slot++) {
            final String id = wheel.get(slot).split("/", 2)[0];
            if (id.isEmpty()) continue;
            try {
                ids[slot] = UUID.fromString(id);
            } catch (IllegalArgumentException e) {
                ids[slot] = null;
            }
        }
        return ids;
    }
}
