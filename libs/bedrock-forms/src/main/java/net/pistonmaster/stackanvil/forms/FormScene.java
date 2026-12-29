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
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

public final class FormScene {
    private final Map<String, JsonElement> initial = new HashMap<>();
    private final JsonArray elements;
    private final JsonArray state;
    private final int[] buttonIndices;

    public FormScene(JsonObject form, JsonArray state, UnaryOperator<String> translator) {
        boolean custom = "custom_form".equals(string(form, "type"));
        this.elements = form.getAsJsonArray(custom ? "content" : "elements");
        this.state = state == null ? new JsonArray() : state;

        this.buttonIndices = new int[elements.size()];
        final JsonArray types = new JsonArray();
        int buttonIndex = 0;
        for (int index = 0; index < elements.size(); index++) {
            final String type = string(elements.get(index).getAsJsonObject(), "type");
            types.add(type);
            this.buttonIndices[index] = type.equals("button") ? buttonIndex++ : -1;
        }
        this.initial.put("#form_button_contents", custom ? new JsonArray() : types);
        this.initial.put("#title_text", form.has("title") ? form.get("title") : new JsonPrimitive(""));
        this.initial.put("#form_text", form.has("content") ? form.get("content") : new JsonPrimitive(""));
        this.initial.put("#form_content_text", this.initial.get("#form_text"));
        this.initial.put("#form_button_length", new JsonPrimitive(custom ? 0 : elements.size()));
        this.initial.put("#custom_form_length", custom ? types : new JsonArray());
        if (custom) {
            this.initial.put("#submit_text", new JsonPrimitive(translator.apply("gui.submit")));
        }
        // Native 1.26.60 shows an authored submit control in action forms as well.
        this.initial.put("#submit_button_visible", new JsonPrimitive(true));
        this.initial.put("#close_button_visible", new JsonPrimitive(true));
        this.initial.put("$desktop_screen", new JsonPrimitive(true));
        this.initial.put("$pocket_screen", new JsonPrimitive(false));
        this.initial.put("#is_using_gamepad", new JsonPrimitive(false));
        this.initial.put("$is_console", new JsonPrimitive(false));
        this.initial.put("#is_using_touch", new JsonPrimitive(false));
    }

    public JsonArray inputs() {
        final JsonArray inputs = new JsonArray();
        for (int index = 0; index < elements.size(); index++) {
            final JsonObject element = elements.get(index).getAsJsonObject();
            final JsonObject input = element.deepCopy();
            input.addProperty("index", index);
            if (index < state.size()) input.add("value", state.get(index).deepCopy());
            if ("input".equals(string(element, "type"))) {
                input.addProperty("max_length", 100);
            }
            if (Set.of("step_slider", "dropdown").contains(string(element, "type"))) {
                input.add("options", options(element).deepCopy());
            }
            if ("slider".equals(string(element, "type"))) {
                input.addProperty("step", element.has("step") ? element.get("step").getAsFloat() : 1F);
                input.addProperty("max", Math.max(element.get("min").getAsFloat(), element.get("max").getAsFloat()));
            }
            inputs.add(input);
        }
        return inputs;
    }

    public Map<String, JsonElement> globals() { return Map.copyOf(initial); }
    public int buttonIndex(int index) { return buttonIndices[index]; }

    private static JsonArray options(final JsonObject element) {
        final String name = "step_slider".equals(string(element, "type")) ? "steps" : "options";
        return element.has(name) && element.get(name).isJsonArray() ? element.getAsJsonArray(name) : new JsonArray();
    }

    private static String string(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }
}
