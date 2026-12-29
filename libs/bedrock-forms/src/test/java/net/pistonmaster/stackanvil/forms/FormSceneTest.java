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
package net.pistonmaster.stackanvil.forms;

import org.junit.jupiter.api.Test;
import com.google.gson.JsonParser;

import static org.junit.jupiter.api.Assertions.*;

final class FormSceneTest {
    @Test
    void sceneNormalizesReversedSliderBoundsWithoutEditingInput() {
        var form = JsonParser.parseString("""
                {"type":"custom_form","content":[{"type":"slider","min":8,"max":2}]}
                """).getAsJsonObject();
        var state = JsonParser.parseString("[8]").getAsJsonArray();
        var scene = new FormScene(form, state, key -> key);
        var slider = scene.inputs().get(0).getAsJsonObject();
        assertEquals(8, slider.get("max").getAsInt());
        assertEquals(1, slider.get("step").getAsInt());
        assertEquals(2, form.getAsJsonArray("content").get(0).getAsJsonObject().get("max").getAsInt());
    }
}
