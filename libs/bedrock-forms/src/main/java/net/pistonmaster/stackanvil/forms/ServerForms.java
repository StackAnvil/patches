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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParser;

import java.util.Set;

/** Field defaults and wire responses for Bedrock server forms. */
public final class ServerForms {
    public static final int MAX_BUTTONS = 1024;
    public static final Set<String> CUSTOM_TYPES = Set.of("label", "header", "divider", "toggle", "input", "slider", "step_slider", "dropdown", "multiselect");
    public static final Set<String> ACTION_TYPES = Set.of("button", "header", "label", "divider");

    private ServerForms() { }

    private static String string(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    /** Serialize the answer after checking it against the server's form. */
    public static String response(final JsonObject form, final JsonElement answer) {
        switch (string(form, "type")) {
            case "custom_form" -> {
                if (answer.isJsonArray()) return responseValues(form, answer.getAsJsonArray()).toString();
            }
            case "modal" -> {
                if (answer.isJsonPrimitive() && answer.getAsJsonPrimitive().isBoolean()) return answer.toString();
            }
            case "form" -> {
                if (answer.isJsonPrimitive() && answer.getAsJsonPrimitive().isNumber()) {
                    final int index = answer.getAsInt();
                    final JsonElement buttons = form.get("buttons");
                    if (buttons != null && buttons.isJsonArray() && index >= 0 && index < buttons.getAsJsonArray().size()
                            && answer.getAsDouble() == index) return Integer.toString(index);
                }
            }
        }
        throw new IllegalArgumentException("Invalid server form response");
    }

    /** Text boundary for hosts that relocate Gson. */
    public static String responseValues(final String form, final String values) {
        return responseValues(JsonParser.parseString(form).getAsJsonObject(),
                values == null ? null : JsonParser.parseString(values).getAsJsonArray()).toString();
    }

    /** Pass null for values to compute the initial response. */
    public static JsonArray responseValues(final JsonObject form, final JsonArray values) {
        if (!"custom_form".equals(string(form, "type")) || !form.has("content") || !form.get("content").isJsonArray()
                || form.getAsJsonArray("content").size() > MAX_BUTTONS) {
            throw new IllegalArgumentException("Invalid custom form content");
        }
        final JsonArray content = form.getAsJsonArray("content");
        if (values != null && values.size() != content.size()) {
            throw new IllegalArgumentException("Custom form response length differs from its content");
        }
        final JsonArray result = new JsonArray();
        for (int index = 0; index < content.size(); index++) {
            final JsonObject element = content.get(index).getAsJsonObject();
            final String type = string(element, "type");
            if (!CUSTOM_TYPES.contains(type)) {
                throw new IllegalArgumentException("Unsupported custom form element");
            }
            final JsonElement value = values == null ? initialValue(element) : values.get(index);
            final boolean valid = switch (type) {
                case "label", "header", "divider" -> value.isJsonNull();
                case "toggle" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
                case "input" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().length() <= 100;
                case "multiselect" -> validSelection(options(element), value);
                case "slider" -> validSliderValue(element, value);
                case "dropdown", "step_slider" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                        && value.getAsDouble() == value.getAsInt() && value.getAsInt() >= 0
                        && value.getAsInt() < options(element).size();
                default -> false;
            };
            if (!valid) {
                throw new IllegalArgumentException("Invalid custom form response value at " + index);
            }
            result.add(value.deepCopy());
        }
        return result;
    }

    private static boolean validSelection(final JsonArray options, final JsonElement value) {
        if (!value.isJsonArray()) return false;
        for (final JsonElement index : value.getAsJsonArray()) {
            if (!index.isJsonPrimitive() || !index.getAsJsonPrimitive().isNumber()
                    || index.getAsDouble() != index.getAsInt() || index.getAsInt() < 0
                    || index.getAsInt() >= options.size()) return false;
        }
        return true;
    }

    private static boolean validSliderValue(final JsonObject element, final JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return false;
        final float position = value.getAsFloat();
        final float min = element.has("min") ? element.get("min").getAsFloat() : -Float.MAX_VALUE;
        final float max = element.has("max") ? element.get("max").getAsFloat() : Float.MAX_VALUE;
        return Float.isFinite(position) && position >= min && position <= Math.max(min, max);
    }

    private static JsonElement initialValue(final JsonObject element) {
        if (Set.of("label", "header", "divider").contains(string(element, "type"))) {
            return JsonNull.INSTANCE;
        }
        if (element.has("default")) {
            return element.get("default");
        }
        return switch (string(element, "type")) {
            case "multiselect" -> new JsonArray();
            case "toggle" -> new JsonPrimitive(false);
            case "input" -> new JsonPrimitive("");
            case "slider" -> element.has("min") ? element.get("min") : JsonNull.INSTANCE;
            default -> new JsonPrimitive(0);
        };
    }

    private static JsonArray options(final JsonObject element) {
        final String name = "step_slider".equals(string(element, "type")) ? "steps" : "options";
        return element.has(name) && element.get(name).isJsonArray() ? element.getAsJsonArray(name) : new JsonArray();
    }
}
