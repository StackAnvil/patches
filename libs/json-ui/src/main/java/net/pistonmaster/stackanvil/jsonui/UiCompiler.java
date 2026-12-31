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
package net.pistonmaster.stackanvil.jsonui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.pistonmaster.cubeconverter.ui.UiDefinitions;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.BiConsumer;

/** Add ordered resource layers, then resolve named controls through the resulting templates. */
public final class UiCompiler {
    private final UiDefinitions definitions = new UiDefinitions(8192, 65536, 128);

    public UiDefinitions definitions() {
        return definitions;
    }

    public void addLayer(Map<String, byte[]> files, boolean base, BiConsumer<String, JsonElement> edits) {
        UiProgram.compile(files, 16 << 20, (path, bytes) -> {
            JsonObject document = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            UiDefinitions.withoutOmittedArrayValues(document);
            definitions.add(path, document, base, edits);
        });
    }
}
