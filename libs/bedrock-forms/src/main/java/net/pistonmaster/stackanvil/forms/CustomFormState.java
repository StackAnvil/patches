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

package net.pistonmaster.stackanvil.forms;

import com.google.gson.JsonParser;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.HashSet;
import java.util.Set;

/** Edits local input state through the same core resolver used by direct and proxy connections. */
public class CustomFormState {
    private final JsonObject form;
    private final JsonArray values;
    private final Set<Integer> expanded = new HashSet<>();
    private final JsonObject[] inputs;

    public CustomFormState(final String form, final String scene) {
        this(JsonParser.parseString(form).getAsJsonObject(), JsonParser.parseString(scene).getAsJsonObject());
    }

    /** Starts from the scene the same resolver produced for the form's initial values. */
    public CustomFormState(final JsonObject form,
                           final JsonObject scene) {
        if (scene.get("format").getAsBigDecimal().intValueExact() != 2)
            throw new IllegalArgumentException("Unsupported custom form scene");
        this.form = form.deepCopy();
        final int count = this.form.getAsJsonArray("content").size();
        this.inputs = new JsonObject[count];
        this.values = new JsonArray();
        for (int i = 0; i < count; i++) this.values.add(JsonNull.INSTANCE);
        for (final JsonElement entry : scene.getAsJsonArray("inputs")) {
            final var input = entry.getAsJsonObject();
            final int index = input.get("index").getAsBigDecimal().intValueExact();
            if (index < 0 || index >= count || this.inputs[index] != null)
                throw new IllegalArgumentException("Invalid custom form input index");
            this.inputs[index] = input.deepCopy();
            this.values.set(index, input.get("value").deepCopy());
        }
        ServerForms.responseValues(this.form, this.values);
    }

    public String type(final int index) {
        return this.input(index).get("type").getAsString();
    }

    public String text(final int index) {
        return this.values.get(index).getAsString();
    }

    public String placeholder(final int index) {
        final var value = this.input(index).get("placeholder");
        return value == null ? "" : value.getAsString();
    }

    public int maxLength(final int index) {
        final var value = this.input(index).get("max_length");
        return value == null ? 100 : value.getAsInt();
    }

    public boolean isSlider(final int index) {
        return this.type(index).equals("slider") || this.type(index).equals("step_slider");
    }

    public boolean setText(final int index, final String value) {
        if (!this.type(index).equals("input")) throw new IllegalArgumentException("Not a text input");
        if (value.length() > this.maxLength(index)) throw new IllegalArgumentException("Custom form text exceeds input limit");
        if (this.text(index).equals(value)) return false;
        this.values.set(index, new JsonPrimitive(value));
        return true;
    }

    public void toggle(final int index) {
        if (!this.type(index).equals("toggle")) throw new IllegalArgumentException("Not a toggle input");
        this.values.set(index, new JsonPrimitive(!this.values.get(index).getAsBoolean()));
    }

    public void expand(final int index) {
        this.input(index);
        if (!this.expanded.remove(index)) this.expanded.add(index);
    }

    public void select(final int index, final int option) {
        final var input = this.input(index);
        if (!Set.of("dropdown", "step_slider", "multiselect").contains(this.type(index))
                || option < 0 || option >= input.getAsJsonArray("options").size())
            throw new IllegalArgumentException("Invalid custom form option");
        if (this.type(index).equals("multiselect")) {
            final boolean[] checked = new boolean[input.getAsJsonArray("options").size()];
            for (final JsonElement entry : this.values.get(index).getAsJsonArray()) checked[entry.getAsInt()] = true;
            checked[option] = !checked[option];
            final JsonArray selection = new JsonArray();
            for (int i = 0; i < checked.length; i++) {
                if (checked[i]) selection.add(i);
            }
            this.values.set(index, selection);
            return;
        }
        this.values.set(index, new JsonPrimitive(option));
        this.expanded.remove(index);
    }

    public void slide(final int index, final double fraction) {
        if (!Double.isFinite(fraction)) throw new IllegalArgumentException("Non-finite slider input");
        final var input = this.input(index);
        final double position = Math.clamp(fraction, 0, 1);
        if (this.type(index).equals("step_slider")) {
            this.select(index, stepIndex((float) position, input.getAsJsonArray("options").size()));
        } else if (this.type(index).equals("slider")) {
            final float min = input.get("min").getAsFloat(), max = input.get("max").getAsFloat();
            final float step = input.get("step").getAsFloat();
            final float units = (max - min) * (float) position / step;
            final float rounded = (float) Math.floor((double) units + .5D);
            this.values.set(index, new JsonPrimitive(Math.clamp(min + rounded * step, min, max)));
        } else throw new IllegalArgumentException("Not a slider input");
    }

    public void adjust(final int index, final int direction) {
        final var input = this.input(index);
        if (Set.of("dropdown", "step_slider").contains(this.type(index)))
            this.select(index, Math.clamp(this.values.get(index).getAsInt() + direction, 0, input.getAsJsonArray("options").size() - 1));
        else if (this.type(index).equals("slider"))
            this.values.set(index, new JsonPrimitive(Math.clamp(this.values.get(index).getAsFloat() + direction * input.get("step").getAsFloat(),
                input.get("min").getAsFloat(), input.get("max").getAsFloat())));
        else if (this.type(index).equals("toggle")) this.toggle(index);
    }

    private JsonObject input(final int index) {
        if (index < 0 || index >= this.inputs.length || this.inputs[index] == null)
            throw new IllegalArgumentException("Invalid custom form input");
        return this.inputs[index];
    }

    public Set<Integer> expanded() {
        return Set.copyOf(this.expanded);
    }

    public JsonArray responseValues() {
        return ServerForms.responseValues(this.form, this.values).deepCopy();
    }

    public JsonArray values() {
        return this.values.deepCopy();
    }

    private static int stepIndex(final float fraction, final int count) {
        if (!Float.isFinite(fraction) || count < 1) throw new IllegalArgumentException("Invalid stepped slider input");
        if (count == 1) return 0;
        // The native multiply and half-step addition both round as float before floor.
        return (int) Math.floor(Math.clamp(fraction, 0, 1) * (count - 1) + .5F);
    }
}
