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

import com.google.gson.JsonParser;

import java.util.function.Function;

import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Evaluates native data-driven UI root definitions ({@code ddui/root/*.json}) against the client data stores.
 * Bedrock 1.26.60 renders them on the OreUI {@code /gameplay/data-driven} route: {@code Context} selects
 * {@code $.<store>.<property>}, {@code Context.List} repeats its children for each list entry as {@code [index]},
 * {@code Visibility} hides its children, and {@code Form.*} components bind getters, setters and actions by path.
 */
public class DataDrivenScreen {

    public static final String ROOT = "ddui/root/";
    private static final int MAX_DEPTH = 64;
    private static final int MAX_ELEMENTS = 512;
    private static final Set<String> CONTAINERS = Set.of("Panel");
    private static final Set<String> OPERATIONS = Set.of("getString", "getBoolean", "getNumber", "getObjectArray", "getObject",
            "setString", "setBoolean", "setNumber", "action", "closeAction");

    private final Map<String, JsonArray> definitions = new HashMap<>();

    /** Later layers replace earlier definitions with the same identifier, like a resource-pack stack. */
    public DataDrivenScreen(final List<Map<String, byte[]>> bottomToTop) {
        this(bottomToTop, bytes -> JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject());
    }

    protected DataDrivenScreen(final List<Map<String, byte[]>> bottomToTop, final Function<byte[], JsonObject> parse) {
        for (final Map<String, byte[]> files : bottomToTop) {
            files.forEach((path, bytes) -> {
                if (!path.startsWith(ROOT) || !path.endsWith(".json") || bytes.length > 1024 * 1024) {
                    return;
                }
                try {
                    final JsonObject root = parse.apply(bytes)
                            .getAsJsonObject("minecraft:ui-root");
                    final String identifier = stringMember(root.getAsJsonObject("description"), "identifier");
                    final JsonElement layout = root.get("layout");
                    // 1.26.70 uses an array and namespaced component ids. Older packs wrap the array in markup.
                    final JsonArray markup = layout.isJsonArray() ? layout.getAsJsonArray() : layout.getAsJsonObject().getAsJsonArray("markup");
                    if (identifier != null && !identifier.isEmpty() && markup != null) {
                        this.definitions.put(identifier, markup);
                    }
                } catch (final RuntimeException malformed) {
                    // Native clients skip a definition that fails to parse.
                }
            });
        }
    }

    private static String stringMember(final JsonObject object, final String name) {
        final JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    public boolean defines(final String screenId) {
        return this.definitions.containsKey(screenId);
    }

    /** Returns null when no pack defines the screen. */
    public Form resolve(final String screenId, final Long instanceId, final Values values, final UnaryOperator<String> text) {
        final JsonArray markup = this.definitions.get(screenId);
        if (markup == null) {
            return null;
        }
        final Evaluation evaluation = new Evaluation(instanceId, values, text);
        for (final JsonElement node : markup) {
            evaluation.node(node, "$", 0);
        }
        return new Form(evaluation.title, List.copyOf(evaluation.root), evaluation.close, evaluation.colorMode);
    }

    public interface Values {
        Object get(String dataStore, String property, String path);
    }

    /** A setter or action path inside one data store property. */
    public record Binding(String dataStore, String property, String path) {
    }

    /**
     * The evaluated screen. {@code colorMode} is the Form.Panel theme class, empty for the default theme. Rows and scroll
     * views keep their children so a native frontend can lay them out; {@link #controls()} lists them in reading order.
     */
    public record Form(String title, List<Element> elements, Binding close, String colorMode) {

        public Form(final String title, final List<Element> elements, final Binding close) {
            this(title, elements, close, "");
        }

        /** Every element in reading order, with rows and scroll views replaced by their children. */
        public List<Element> controls() {
            final List<Element> controls = new ArrayList<>();
            flatten(this.elements, controls);
            return controls;
        }

        private static void flatten(final List<Element> elements, final List<Element> controls) {
            for (final Element element : elements) {
                switch (element) {
                    case Row row -> flatten(row.children(), controls);
                    case Scroll scroll -> flatten(scroll.children(), controls);
                    default -> controls.add(element);
                }
            }
        }

    }

    public sealed interface Element permits Text, Divider, Spacing, Button, Toggle, Slider, Dropdown, TextField, Image, Row, Scroll {
    }

    /** {@code styleId} selects a theme class for this text only. */
    public record Text(String text, boolean header, String styleId) implements Element {

        public Text(final String text, final boolean header) {
            this(text, header, "");
        }

    }

    public record Divider() implements Element {
    }

    public record Spacing() implements Element {
    }

    /**
     * OreUI draws {@code imageSrc} only when the definition also names a non-empty {@code imagePack}. A horizontal button
     * shares its row with its neighbors.
     */
    public record Button(String label, String tooltip, Binding action, boolean closes, boolean disabled, String imageSrc,
                         String imagePack, boolean horizontal) implements Element {

        public Button(final String label, final String tooltip, final Binding action, final boolean closes, final boolean disabled) {
            this(label, tooltip, action, closes, disabled, "", "", false);
        }

    }

    public record Toggle(String label, String description, Binding binding, boolean value, boolean disabled) implements Element {
    }

    /** {@code fixedFormatDigits} is negative when the value text uses JavaScript number formatting. */
    public record Slider(String label, String description, Binding binding, double value, double min, double max, double step,
                         boolean disabled, int fixedFormatDigits) implements Element {

        public Slider(final String label, final String description, final Binding binding, final double value, final double min,
                      final double max, final double step, final boolean disabled) {
            this(label, description, binding, value, min, max, step, disabled, -1);
        }

    }

    public record Dropdown(String label, String description, Binding binding, double value, List<Option> options,
                           boolean disabled) implements Element {
    }

    public record Option(String label, double value, String description) {
        public Option(final String label, final double value) {
            this(label, value, "");
        }
    }

    public record TextField(String label, String description, Binding binding, String value, boolean disabled) implements Element {
    }

    /**
     * Form.Image. A width in (0, 1] is a fraction of the row; other widths fill it. A click presses {@code action} only
     * while the image is clickable.
     */
    public record Image(String src, String pack, double width, String tooltip, Binding action, boolean clickable) implements Element {
    }

    /** Form.HorizontalStack: children share one centered row. */
    public record Row(List<Element> children) implements Element {
    }

    /** Form.ScrollView: children scroll inside the panel. */
    public record Scroll(List<Element> children) implements Element {
    }

    private record Reference(String dataStore, String property, String path, String operation) {
    }

    private static final class Evaluation {

        private final Long instanceId;
        private final Values values;
        private final UnaryOperator<String> text;
        private final List<Element> root = new ArrayList<>();
        private List<Element> elements = this.root;
        private int count;
        private String title = "";
        private String colorMode = "";
        private Binding close;

        private Evaluation(final Long instanceId, final Values values, final UnaryOperator<String> text) {
            this.instanceId = instanceId;
            this.values = values;
            this.text = text;
        }

        private void node(final JsonElement element, final String context, final int depth) {
            if (depth > MAX_DEPTH || this.count >= MAX_ELEMENTS || !element.isJsonObject()) {
                return;
            }
            final JsonObject node = element.getAsJsonObject();
            final JsonArray children = node.has("children") && node.get("children").isJsonArray()
                    ? node.getAsJsonArray("children") : new JsonArray();
            // The 1.26.70.3 OreUI renderer also accepts literal text and groups without a component.
            if (!node.has("component")) {
                if (node.has("text") && !node.get("text").isJsonNull()) {
                    final String literal = stringMember(node, "text");
                    if (literal != null && !literal.isEmpty()) {
                        this.add(new Text(literal, false, ""));
                    }
                } else {
                    this.children(children, context, depth);
                }
                return;
            }
            final String component = stringMember(node, "component");
            if (component == null) {
                return;
            }
            // The 1.26.70 script_ui mc_custom_form uses dotted component names with inline attributes.
            final boolean inline = component.startsWith("minecraft:form.") || component.equals("minecraft:primitive_checkbox");
            final JsonObject attribs = inline ? node : node.has("attribs") && node.get("attribs").isJsonObject()
                    ? node.getAsJsonObject("attribs") : new JsonObject();
            switch (component) {
                case "Context", "minecraft:context" -> this.children(children, this.path(attribs.get("data"), context), depth);
                case "Context.List", "minecraft:context_list" -> {
                    final String list = this.path(attribs.get("data"), context);
                    final Reference reference = reference(list);
                    final List<?> entries = reference == null ? null
                            : entries(this.values.get(reference.dataStore(), reference.property(), reference.path()));
                    if (entries != null) {
                        for (int index = 0; index < entries.size(); index++) {
                            this.children(children, list + "[" + index + "]", depth);
                        }
                    }
                }
                case "Visibility", "minecraft:visibility" -> {
                    if (truth(this.value(attribs, "visible", context))) {
                        this.children(children, context, depth);
                    }
                }
                case "Form.Text", "minecraft:form_text", "minecraft:form.text" -> {
                    final String value = this.string(attribs, "text", context);
                    final boolean header = "header".equals(this.value(attribs, "type", context));
                    if (header && this.title.isEmpty() && this.root.isEmpty() && this.elements == this.root) {
                        this.title = value;
                    } else {
                        this.add(new Text(value, header, this.raw(attribs, "styleId", context)));
                    }
                }
                case "Form.CloseButton", "minecraft:form_close_button", "minecraft:form.close_button" -> this.close = this.binding(attribs, "onClick", context);
                case "Form.Panel", "minecraft:form_panel", "minecraft:form.panel" -> {
                    if (this.colorMode.isEmpty()) {
                        this.colorMode = this.raw(attribs, inline ? "style_id" : "colorMode", context);
                    }
                    this.children(children, context, depth);
                }
                case "Form.ScrollView", "minecraft:form_scroll_view" -> this.add(new Scroll(this.nested(children, context, depth)));
                case "Form.HorizontalStack", "minecraft:form_horizontal_stack" -> this.add(new Row(this.nested(children, context, depth)));
                case "Form.Spacing", "minecraft:form_spacing", "minecraft:form.spacing", "Panel.Spacing" -> this.add(new Spacing());
                case "Form.Divider", "minecraft:form_divider" -> this.add(new Divider());
                case "Form.Button", "minecraft:form_button" -> {
                    final Reference action = this.reference(attribs, "onClick", context);
                    this.add(new Button(this.string(attribs, "label", context), this.string(attribs, "tooltip", context),
                            action == null ? null : new Binding(action.dataStore(), action.property(), action.path()),
                            action != null && action.operation().equals("closeAction"), truth(this.value(attribs, "disabled", context)),
                            this.raw(attribs, "imageSrc", context), this.raw(attribs, "imagePackId", context),
                            "horizontal".equals(this.value(attribs, "type", context))));
                }
                case "Form.Image", "minecraft:form_image" -> this.add(new Image(this.raw(attribs, "src", context), this.raw(attribs, "pack", context),
                        number(this.value(attribs, "width", context), 0), this.string(attribs, "tooltip", context),
                        this.binding(attribs, "onClick", context), truth(this.value(attribs, "clickable", context))));
                case "minecraft:primitive_checkbox" -> this.add(new Toggle("", "", null,
                        truth(this.value(attribs, "checked", context)), truth(this.value(attribs, "disabled", context))));
                case "Form.Switch", "minecraft:form_switch" -> this.add(new Toggle(this.string(attribs, "title", context),
                        this.string(attribs, "description", context), this.binding(attribs, "onChange", context),
                        truth(this.value(attribs, "value", context)), truth(this.value(attribs, "disabled", context))));
                case "Form.Slider", "minecraft:form_slider" -> {
                    // OreUI defaults a missing range to 0..100 and a missing or zero step to 1.
                    final double step = number(this.value(attribs, "step", context), 1);
                    final Object digits = this.value(attribs, "fixedFormatDigits", context);
                    this.add(new Slider(this.string(attribs, "title", context), this.string(attribs, "description", context),
                            this.binding(attribs, "onChange", context), number(this.value(attribs, "value", context), 0),
                            number(this.value(attribs, "minValue", context), 0), number(this.value(attribs, "maxValue", context), 100),
                            step == 0 ? 1 : step, truth(this.value(attribs, "disabled", context)),
                            digits instanceof Number number ? (int) Math.clamp(number.doubleValue(), 0, 100) : -1));
                }
                case "Form.Dropdown", "minecraft:form_dropdown" -> {
                    final List<Option> options = new ArrayList<>();
                    final JsonElement source = attribs.get("options");
                    final List<?> entries = source instanceof JsonArray array ? array.asList() : entries(this.evaluate(source, context));
                    if (entries != null) {
                        for (int index = 0; index < entries.size(); index++) {
                            final Object entry = entries.get(index);
                            if (entry instanceof JsonObject option) {
                                final String label = stringMember(option, "label");
                                final double value = option.get("value") instanceof JsonPrimitive id && id.isNumber() ? id.getAsDouble() : index;
                                final String description = stringMember(option, "description");
                                options.add(new Option(this.text.apply(label == null ? "" : label), value,
                                        description == null ? "" : this.text.apply(description)));
                            } else if (entry instanceof Map<?, ?> option) {
                                options.add(new Option(this.text.apply(option.get("label") instanceof String label ? label : ""),
                                        number(option.get("value"), index),
                                        option.get("description") instanceof String description ? this.text.apply(description) : ""));
                            }
                        }
                    }
                    this.add(new Dropdown(this.string(attribs, "label", context), this.string(attribs, "description", context),
                            this.binding(attribs, "onChange", context), number(this.value(attribs, "value", context), 0),
                            List.copyOf(options), truth(this.value(attribs, "disabled", context))));
                }
                case "Form.TextField", "minecraft:form_textfield", "minecraft:form.textfield" -> this.add(new TextField(this.string(attribs, "label", context),
                        this.string(attribs, "description", context), this.binding(attribs, "onChange", context),
                        this.string(attribs, "value", context), truth(this.value(attribs, "disabled", context))));
                default -> {
                    if (CONTAINERS.contains(component)) {
                        this.children(children, context, depth);
                    }
                }
            }
        }

        private void add(final Element element) {
            this.elements.add(element);
            this.count++;
        }

        private List<Element> nested(final JsonArray children, final String context, final int depth) {
            final List<Element> parent = this.elements;
            final List<Element> nested = new ArrayList<>();
            this.elements = nested;
            try {
                this.children(children, context, depth);
            } finally {
                this.elements = parent;
            }
            return List.copyOf(nested);
        }

        private void children(final JsonArray children, final String context, final int depth) {
            if (context == null) {
                return;
            }
            for (final JsonElement child : children) {
                this.node(child, context, depth + 1);
            }
        }

        private String path(final JsonElement data, final String context) {
            if (data == null || !data.isJsonObject()) {
                return null;
            }
            final JsonObject object = data.getAsJsonObject();
            if (object.has("$path")) {
                final String path = stringMember(object, "$path");
                if (path == null) {
                    return null;
                }
                return this.instanceId == null ? path : path.replace("{instanceId}", Long.toString(this.instanceId));
            }
            if (object.has("$relativePath") && context != null) {
                final String relative = stringMember(object, "$relativePath");
                if (relative != null && (relative.equals("$") || relative.startsWith("$.") || relative.startsWith("$["))) {
                    return context + relative.substring(1);
                }
            }
            return null;
        }

        private Object value(final JsonObject attribs, final String name, final String context) {
            return this.evaluate(attribs.get(name), context);
        }

        private Object evaluate(final JsonElement value, final String context) {
            if (value == null || value.isJsonNull()) {
                return null;
            }
            if (value.isJsonPrimitive()) {
                final JsonPrimitive primitive = value.getAsJsonPrimitive();
                return primitive.isBoolean() ? primitive.getAsBoolean()
                        : primitive.isNumber() ? primitive.getAsDouble() : primitive.getAsString();
            }
            if (value.isJsonObject() && value.getAsJsonObject().has("$not")) {
                return !truth(this.evaluate(value.getAsJsonObject().get("$not"), context));
            }
            final Reference reference = reference(this.path(value, context));
            if (reference == null || !reference.operation().startsWith("get")) {
                return null;
            }
            return this.values.get(reference.dataStore(), reference.property(), reference.path());
        }

        /** An untranslated string attribute, such as an image path, pack identifier or theme class. */
        private String raw(final JsonObject attribs, final String name, final String context) {
            return this.value(attribs, name, context) instanceof String value ? value : "";
        }

        private String string(final JsonObject attribs, final String name, final String context) {
            return this.value(attribs, name, context) instanceof String value ? this.text.apply(value) : "";
        }

        private Reference reference(final JsonObject attribs, final String name, final String context) {
            final Reference reference = reference(this.path(attribs.get(name), context));
            return reference == null || reference.operation().isEmpty() || reference.operation().startsWith("get") ? null : reference;
        }

        private Binding binding(final JsonObject attribs, final String name, final String context) {
            final Reference reference = this.reference(attribs, name, context);
            return reference == null ? null : new Binding(reference.dataStore(), reference.property(), reference.path());
        }

        private static Reference reference(final String path) {
            if (path == null || !path.startsWith("$.")) {
                return null;
            }
            final String[] parts = path.substring(2).split("\\.", -1);
            if (parts.length < 2) {
                return null;
            }
            int end = parts.length;
            String operation = "";
            if (end > 2 && OPERATIONS.contains(parts[end - 1])) {
                operation = parts[--end];
            } else if (end > 2 && parts[end - 1].equals("length")) {
                // Bedrock 1.26.70.3 OreUI reads the numeric variable including its .length suffix.
                operation = "getNumber";
            }
            return new Reference(parts[0], parts[1], String.join(".", List.of(parts).subList(2, end)), operation);
        }

        /**
         * A list value. Script API arrays reach the data store as maps keyed by index plus a numeric {@code length},
         * which OreUI reads as array-like objects, so their entries come in index order whatever the map order.
         */
        private static List<?> entries(final Object value) {
            if (value instanceof List<?> list) {
                return list;
            }
            if (value instanceof Map<?, ?> map && map.get("length") instanceof Number length) {
                final int size = (int) Math.clamp(length.doubleValue(), 0, MAX_ELEMENTS);
                final List<Object> entries = new ArrayList<>(size);
                for (int index = 0; index < size; index++) {
                    entries.add(map.get(Integer.toString(index)));
                }
                return entries;
            }
            return null;
        }

        private static boolean truth(final Object value) {
            return value instanceof Boolean bool ? bool : value instanceof Number number && number.doubleValue() != 0;
        }

        private static double number(final Object value, final double fallback) {
            return value instanceof Number number ? number.doubleValue() : fallback;
        }

    }

}
