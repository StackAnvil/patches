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

package net.pistonmaster.stackanvil.jsonui;

/** Pointer geometry for authored scrollbars. Native layout math remains a separate parity boundary. */
public final class NativeUiScroll {
    private NativeUiScroll() {}

    public static boolean horizontal(final NativeUiLayout.Box view) {
        final var thumb = descendant(view, view.node().string("scrollbar_box", ""));
        return thumb != null ? thumb.node().string("draggable", "vertical").equals("horizontal")
            : view.node().string("scroll_direction", "vertical").equals("horizontal");
    }

    public static float maximum(final NativeUiLayout.Box view) {
        return Math.max(0, horizontal(view) ? view.content().width() - view.scrollViewport().width()
            : view.content().height() - view.scrollViewport().height());
    }

    public static Model model(final NativeUiLayout.Box view, final float offset) {
        final var track = descendant(view, view.node().string("scrollbar_track", ""));
        final var thumb = descendant(view, view.node().string("scrollbar_box", ""));
        if (track == null || thumb == null) return null;
        final boolean horizontal = horizontal(view);
        final float maximum = maximum(view);
        final float content = horizontal ? view.content().width() : view.content().height();
        final float viewport = horizontal ? view.scrollViewport().width() : view.scrollViewport().height();
        final float length = horizontal ? track.bounds().width() : track.bounds().height();
        final int axis = horizontal ? 0 : 1;
        final var minimum = thumb.node().properties().getAsJsonArray("min_size");
        final float minimumLength = minimum != null && minimum.size() == 2
            ? NativeUiLayout.dimension(minimum.get(axis), length, 0, 0) : 0;
        final float extent = Math.clamp(content > 0 ? length * Math.min(1, viewport / content) : length,
            Math.clamp(minimumLength, 0, length), length);
        final float position = maximum > 0 ? (length - extent) * Math.clamp(offset, 0, maximum) / maximum : 0;
        final var bounds = horizontal
            ? new NativeUiLayout.Rect(track.bounds().x() + position, thumb.bounds().y(), extent, thumb.bounds().height())
            : new NativeUiLayout.Rect(thumb.bounds().x(), track.bounds().y() + position, thumb.bounds().width(), extent);
        return new Model(thumb, track.bounds(), bounds, track.clip().intersect(thumb.clip()), maximum,
            Math.clamp(offset, 0, maximum), horizontal);
    }

    public static NativeUiLayout.Box descendant(final NativeUiLayout.Box box, final String name) {
        return descendant(box, name, box.node().scroll());
    }

    private static NativeUiLayout.Box descendant(final NativeUiLayout.Box box, final String name, final boolean scrollOwner) {
        if (name.isEmpty()) return null;
        for (final var child : box.children()) {
            if (child.node().name().equals(name)) return child;
            // A nested scroll view owns a separate set of named content, viewport and scrollbar controls.
            if (scrollOwner && child.node().scroll()) continue;
            final var found = descendant(child, name, scrollOwner);
            if (found != null) return found;
        }
        return null;
    }

    public record Model(NativeUiLayout.Box originalThumb, NativeUiLayout.Rect track, NativeUiLayout.Rect thumb,
                 NativeUiLayout.Rect clip, float maximum, float offset, boolean horizontal) {
        public boolean containsTrack(final double x, final double y) { return this.track.intersect(this.clip).contains(x, y); }
        public boolean containsThumb(final double x, final double y) { return this.thumb.intersect(this.clip).contains(x, y); }
        public float pointer(final double x, final double y) { return (float) (this.horizontal ? x : y); }
        public float start() { return this.horizontal ? this.thumb.x() : this.thumb.y(); }
        public float extent() { return this.horizontal ? this.thumb.width() : this.thumb.height(); }
        public float offsetAt(final float pointer, final float grab) {
            final float travel = this.horizontal ? this.track.width() - this.thumb.width() : this.track.height() - this.thumb.height();
            final float start = this.horizontal ? this.track.x() : this.track.y();
            return travel > 0 ? Math.clamp((pointer - start - grab) / travel, 0, 1) * this.maximum : 0;
        }
    }
}
