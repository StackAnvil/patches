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

package net.pistonmaster.stackanvil.replay;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Live changes run after rewinding. Only steps for the current frame enter replay history. */
public final class PhysicalSteps {
    private final List<Runnable> live = new ArrayList<>();
    private final List<DeferredStep> next = new ArrayList<>();

    public void live(Runnable action) {
        live.add(action);
    }

    public void defer(long frame, Runnable action) {
        next.add(new DeferredStep(frame + 1, action));
    }

    public void apply(long frame, Consumer<Runnable> record) {
        live.forEach(Runnable::run);
        live.clear();
        var due = next.stream().filter(step -> step.frame() == frame).toList();
        next.removeIf(step -> step.frame() <= frame);
        due.forEach(step -> record.accept(step.action()));
    }

    private record DeferredStep(long frame, Runnable action) {}
}
