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

/** A resolved native type-3 anchor, including a renderer's inside-parent override. */
public record NativeUiCursorPlacement(float x, float y, boolean insideParent) {
    public NativeUiCursorPlacement {
        if (!Float.isFinite(x) || !Float.isFinite(y)) throw new IllegalArgumentException("Non-finite native UI anchor");
    }

    public NativeUiLayout.Size offset(final UiScene.Node node, final NativeUiLayout.Rect bounds,
                               final NativeUiLayout.Rect parent, final float offsetX, final float offsetY) {
        // Bedrock 1.26.60.5 RenderComponent type 3: these are local offsets,
        // not global positions. Centering takes precedence over parent fitting.
        if (node.flag("follows_cursor", false)) {
            return new NativeUiLayout.Size((this.x - bounds.width() * .5F) - (bounds.x() - offsetX),
                (this.y - bounds.height() * .5F) - (bounds.y() - offsetY));
        }
        if (!this.insideParent && !node.flag("follows_cursor_inside_parent", false)) return null;
        if (bounds.width() == 0 || bounds.height() == 0) return new NativeUiLayout.Size(30000, 30000);
        final float right = parent.width() < 0 ? parent.x() : parent.x() + parent.width();
        final float bottom = parent.height() < 0 ? parent.y() : parent.y() + parent.height();
        final float x = this.x + bounds.width() + 10 <= right ? this.x + 10 : (this.x - bounds.width()) - 10;
        final float y = this.y + bounds.height() + 10 <= bottom ? this.y + 10 : (this.y - bounds.height()) - 10;
        return new NativeUiLayout.Size((offsetX - bounds.x()) + x, (offsetY - bounds.y()) + y);
    }
}
