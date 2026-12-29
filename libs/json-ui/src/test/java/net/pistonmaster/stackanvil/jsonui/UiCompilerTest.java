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

import org.junit.jupiter.api.Test;

import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UiCompilerTest {

    @Test
    void aMalformedSiblingDoesNotSuppressAnInheritedControl() {
        var compiler = new UiCompiler();
        var file = """
                {"namespace":"demo","base":{"type":"label","text":"old"},"child@demo.base":{"text":"new"}}
                """;
        compiler.addLayer(Map.of("ui/broken.json", new byte[]{123},
                "ui/demo.json", file.getBytes(StandardCharsets.UTF_8)), true, (name, edits) -> {});
        var child = compiler.definitions().templates().resolve("demo.child");
        assertEquals("label", child.get("type").getAsString());
        assertEquals("new", child.get("text").getAsString());
        assertTrue(NativeUiExpressions.evaluate("(#count > 1)", Map.of("#count", new JsonPrimitive(2))).getAsBoolean());
    }
}
