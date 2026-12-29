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
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

final class DataDrivenScreenTest {
    @Test
    void laterPackReplacesLayoutForSameIdentifier() {
        String layout = """
                {"minecraft:ui-root":{"description":{"identifier":"demo"},"layout":[
                  {"component":"Form.Button","attribs":{"label":"LABEL"}}]}}
                """;
        var low = Map.of("ddui/root/screen.json", layout.replace("LABEL", "first").getBytes(StandardCharsets.UTF_8));
        var high = Map.of("ddui/root/screen.json", layout.replace("LABEL", "second").getBytes(StandardCharsets.UTF_8));
        var form = new DataDrivenScreen(List.of(low, high)).resolve("demo", null, (store, key, path) -> null, text -> text);
        assertEquals("second", ((DataDrivenScreen.Button) form.controls().getFirst()).label());
    }
}
