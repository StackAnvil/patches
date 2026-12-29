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

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiToggleTest {
    @Test
    void radioInitializationUsesItsIndexInsteadOfTheOrdinaryDefaultState() {
        final var properties = properties(true, 4);
        properties.addProperty("toggle_default_state", true);
        properties.addProperty("toggle_group_default_selected", 2);
        assertFalse(NativeUiToggle.parse(properties).initialChecked(2));
        properties.addProperty("toggle_group_forced_index", -1);
        assertTrue(NativeUiToggle.parse(properties).initialChecked(2));
        properties.addProperty("radio_toggle_group", false);
        assertTrue(NativeUiToggle.parse(properties).initialChecked(0));
    }

    @Test
    void radioSelectionClearsOtherIndicesIncludingOrdinaryTogglesButPreservesDuplicates() {
        final var selected = new NativeUiToggle.State(NativeUiToggle.parse(properties(true, 1)), 0);
        final var duplicate = new NativeUiToggle.State(NativeUiToggle.parse(properties(false, 1)), 0);
        final var sibling = new NativeUiToggle.State(NativeUiToggle.parse(properties(false, 2)), 0);
        duplicate.bindChecked(true);
        sibling.bindChecked(true);
        final var change = selected.button(button("button.menu_select"), true);
        assertNotNull(change);
        duplicate.sibling(change);
        sibling.sibling(change);
        assertTrue(selected.checked());
        assertTrue(duplicate.checked());
        assertFalse(sibling.checked());
        assertNotNull(selected.button(button("button.menu_select"), true));
    }

    @Test
    void directionalButtonsRespectTheComponentGateAndCheckedState() {
        final var properties = properties(false, -1);
        final var disabled = new NativeUiToggle.State(NativeUiToggle.parse(properties), 0);
        assertNull(disabled.button(button("toggle.on"), true));
        properties.addProperty("enable_directional_toggling", true);
        final var input = new NativeUiToggle.State(NativeUiToggle.parse(properties), 0);
        assertNotNull(input.button(button("toggle.on"), true));
        assertNull(input.button(button("toggle.on"), true));
        assertTrue(input.checked());
        assertNull(input.button(button("toggle.off"), false));
        assertNotNull(input.button(button("toggle.off"), true));
        assertFalse(input.checked());
    }

    @Test
    void hoverTogglingPublishesChangesWithoutButtonNotificationAndIgnoresRepeatedEntry() {
        final var properties = properties(false, -1);
        properties.addProperty("toggle_on_hover", true);
        final var input = new NativeUiToggle.State(NativeUiToggle.parse(properties), 0);
        final var entered = input.hover(true);
        assertNotNull(entered);
        assertTrue(entered.checked());
        assertFalse(entered.notifyController());
        assertNull(input.hover(true));
        assertNull(input.hover(false));
        assertFalse(input.hover(true).checked());
    }

    private static JsonObject properties(final boolean radio, final int index) {
        final var properties = new JsonObject();
        properties.addProperty("toggle_name", "navigation_tab");
        properties.addProperty("radio_toggle_group", radio);
        properties.addProperty("toggle_group_forced_index", index);
        properties.addProperty("toggle_on_button", "toggle.on");
        properties.addProperty("toggle_off_button", "toggle.off");
        return properties;
    }

    private static NativeUiInput.ButtonEvent button(final String target) {
        return new NativeUiInput.ButtonEvent(0, NativeUiInput.symbol(target), 0, 1, true, 1,
            NativeUiInput.Scope.DEFAULT, true, true);
    }
}
