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

import java.util.List;

/** Domain state and responses for an authored screen; geometry and input belong to the shared screen. */
public interface NativeUiController {
    String title();
    UiScene.Node root();
    void validateVisibleControls();
    void validateResponseControls(List<UiScene.Node> controls);
    boolean current();
    Activation activate(UiScene.Node node);
    void cancel();
    void failed(RuntimeException error);

    /** Accept a server-initiated dialog close without sending a user cancellation. */
    default boolean clearDialog() { return false; }

    /** Keep the game HUD unless the domain's host screen excludes underlying screens. */
    default boolean renderHud() { return true; }

    default Activation dismiss() { this.cancel(); return Activation.CLOSE; }
    default Inputs inputs() { return null; }
    default void refresh() {}
    /** Returns true once when state outside input events, such as a finished image download, changed the scene. */
    default boolean refreshRequested() { return false; }

    enum Activation { STAY, CLOSE, REPLACED }

    /** Editable values addressed by the controller's original input indices. */
    interface Inputs {
        int maxLength(int index);
        String text(int index);
        String placeholder(int index);
        boolean setText(int index, String value);
        boolean isSlider(int index);
        void slide(int index, double fraction);
        void adjust(int index, int direction);
    }
}
