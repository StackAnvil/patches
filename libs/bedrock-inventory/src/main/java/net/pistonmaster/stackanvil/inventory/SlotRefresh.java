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
package net.pistonmaster.stackanvil.inventory;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** A successful craft still needs full container snapshots and authoritative output stacks. */
public final class SlotRefresh<C, T extends SlotRefresh.Target<C>> {
    public interface Target<C> {
        C container();
        int slot();
        boolean matches();
    }

    private final Set<T> targets;
    private final Set<C> inventories;
    private final Set<T> refreshedTargets = new HashSet<>();

    public SlotRefresh(Collection<T> targets, Collection<C> inventories) {
        this.targets = new HashSet<>(targets);
        this.inventories = new HashSet<>(inventories);
    }

    public Set<T> targets() { return Set.copyOf(targets); }

    public void replace(Collection<T> updated) {
        targets.clear();
        targets.addAll(updated);
        refreshedTargets.retainAll(targets);
    }

    public void observe(final C container, final boolean fullContent, final int slot) {
        if (fullContent) {
            this.inventories.remove(container);
        }
        for (final T target : this.targets) {
            if (target.container() == container && (fullContent || target.slot() == slot)) {
                if (target.matches()) {
                    this.refreshedTargets.add(target);
                } else {
                    this.refreshedTargets.remove(target);
                }
            }
        }
    }

    public boolean isComplete() {
        return this.refreshedTargets.containsAll(this.targets) && this.inventories.isEmpty();
    }
}
