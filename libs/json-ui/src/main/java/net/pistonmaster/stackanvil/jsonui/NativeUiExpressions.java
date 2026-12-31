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
import com.google.gson.JsonNull;
import java.util.Map;
import java.util.function.Function;
import net.pistonmaster.cubeconverter.ui.UiExpressions;

/** Client scanner recovery for CubeConverter UI expressions. */
public final class NativeUiExpressions {

    private static final UiExpressions.Syntax SYNTAX = new UiExpressions.Syntax() {
        @Override
        public boolean acceptUnmatchedClosers() {
            return true;
        }
    };

    private NativeUiExpressions() {
    }

    public static JsonElement evaluate(final String input, final Map<String, JsonElement> values) {
        return evaluate(input, key -> values.getOrDefault(key, JsonNull.INSTANCE));
    }

    public static JsonElement evaluate(final String input, final Function<String, JsonElement> values) {
        if (input.length() > 8192) {
            throw new IllegalArgumentException("UI expression is too long");
        }
        return UiExpressions.evaluate(UiProgram.groupInput(input), values, SYNTAX);
    }

    public static boolean truth(final JsonElement value) {
        return UiExpressions.truth(value);
    }

    public static String text(final JsonElement value) {
        return UiExpressions.text(value);
    }

}
