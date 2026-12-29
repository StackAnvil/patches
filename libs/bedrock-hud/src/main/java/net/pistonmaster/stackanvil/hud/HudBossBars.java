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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Bedrock boss bars in native collection order and the Java bar presentation chosen for each one. */
public class HudBossBars {

    private final Map<Long, Bar> bars = new LinkedHashMap<>();
    private String sentRoot;
    private String sentSidebar;

    public boolean add(final long uniqueId, final String name, final float progress, final int color, final int overlay) {
        return this.bars.putIfAbsent(uniqueId, new Bar(uniqueId, name, progress, color, overlay)) == null;
    }

    public Bar get(final long uniqueId) {
        return this.bars.get(uniqueId);
    }

    public Bar remove(final long uniqueId) {
        return this.bars.remove(uniqueId);
    }

    public List<Bar> bars() {
        return List.copyOf(this.bars.values());
    }

    public List<String> names() {
        return this.bars.values().stream().map(bar -> bar.name).toList();
    }

    /**
     * Applies the accepted HUD's per-bar visibility only when the client supports native HUD roots.
     * Returns the bars whose Java presentation must change, in
     * native order, with the Java name each visible bar showed before this update.
     */
    public List<Change> present(final boolean nativeHudAvailable, final Function<List<String>, List<Boolean>> visibility) {
        final List<Bar> current = this.bars();
        final List<Boolean> visible = nativeHudAvailable ? visibility.apply(this.names()) : List.of();
        final List<Change> changes = new ArrayList<>();
        for (int i = 0; i < current.size(); i++) {
            final Bar bar = current.get(i);
            final boolean show = i >= visible.size() || visible.get(i);
            final String previousName = bar.javaName;
            if (show != (previousName != null) || show && !bar.name.equals(previousName)) {
                changes.add(new Change(bar, show, previousName));
            }
            bar.javaName = show ? bar.name : null;
        }
        return changes;
    }

    /** Returns false when the HUD root matches the one the client already displays. */
    public boolean retainRoot(final String root) {
        if (root.equals(this.sentRoot)) {
            return false;
        }
        this.sentRoot = root;
        return true;
    }

    /** Boss updates only require a new sidebar packet when they change its presentation. */
    public boolean retainSidebar(final String sidebar) {
        if (sidebar.equals(this.sentSidebar)) {
            return false;
        }
        this.sentSidebar = sidebar;
        return true;
    }

    public static final class Bar {

        private final long uniqueId;
        private String name;
        private float progress;
        private int color;
        private int overlay;
        private String javaName;

        private Bar(final long uniqueId, final String name, final float progress, final int color, final int overlay) {
            this.uniqueId = uniqueId;
            this.name = name;
            this.progress = progress;
            this.color = color;
            this.overlay = overlay;
        }

        public long uniqueId() {
            return this.uniqueId;
        }

        public String name() {
            return this.name;
        }

        public float progress() {
            return this.progress;
        }

        /** The Bedrock color index, which Java boss events map with {@code HudPackets.javaBossBarColor}. */
        public int color() {
            return this.color;
        }

        public int overlay() {
            return this.overlay;
        }

        public boolean javaVisible() {
            return this.javaName != null;
        }

        public void setName(final String name) {
            this.name = name;
        }

        public void setProgress(final float progress) {
            this.progress = progress;
        }

        public void setStyle(final int color, final int overlay) {
            this.color = color;
            this.overlay = overlay;
        }

    }

    public record Change(Bar bar, boolean show, String previousName) {

        public boolean added() {
            return this.show && this.previousName == null;
        }

        public boolean removed() {
            return !this.show && this.previousName != null;
        }

    }

}
