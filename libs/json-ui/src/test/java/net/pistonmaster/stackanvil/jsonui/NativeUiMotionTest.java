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

import com.google.gson.JsonPrimitive;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class NativeUiMotionTest {
    @Test
    void settledTitleKeepsItsPixelRowAcrossFrameRates() {
        final var panel = UiScene.parse("""
            {"format":1,"root":{"name":"menu","type":"panel","size":[176,148],"children":[
              {"name":"title","type":"label","anchor_from":"top_left","anchor_to":"top_left",
               "size":[158,10],"offset":[15,10],"text":"Storage test"}]}}
            """, Set.of()).root();
        final var pointer = new NativeUiCursorPlacement(0, 0, true);
        for (final int frames : new int[]{7, 13, 24, 31, 60, 87}) {
            final float[] offset = {180};
            final var solver = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0),
                (node, key, axis) -> node == panel && key.equals("offset") && axis == 1
                    ? NativeUiDimension.parse(new JsonPrimitive(offset[0])) : null);
            var box = solver.layout(panel, 640, 360, Map.of());
            for (int i = 1; i <= frames; i++) {
                offset[0] = 180 * (1 - (float) i / frames);
                box = solver.animate(Set.of(panel), Set.of(), pointer);
            }
            final var title = box.children().getFirst().bounds();
            assertEquals(234, NativeUiFont.origin(title.x(), title.y(), 1, 2).y() * 2, "frames=" + frames);
        }
    }
}
