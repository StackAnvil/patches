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
package net.pistonmaster.stackanvil.hud;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Sidebar<T> {

    private final Map<String, T> objectives = new HashMap<>();

    private String sidebarName = "";
    private String sidebarTitle = "";

    public void setSidebar(final String name, final String title) {
        this.sidebarName = name;
        this.sidebarTitle = title;
    }

    public T sidebar() {
        return this.objectives.get(this.sidebarName);
    }

    public String sidebarTitle() {
        return this.sidebarTitle;
    }

    public boolean hasObjective(final String name) {
        return this.objectives.containsKey(name);
    }

    public T getObjective(final String name) {
        return this.objectives.get(name);
    }

    public void addObjective(final String name, final T objective) {
        this.objectives.put(name, objective);
    }

    public void removeObjective(final String name) {
        this.objectives.remove(name);
        if (this.sidebarName.equals(name)) {
            this.setSidebar("", "");
        }
    }

    public Collection<T> objectives() {
        return Collections.unmodifiableCollection(this.objectives.values());
    }

}
