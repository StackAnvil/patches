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

import java.util.function.BiPredicate;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

/** Bounded resolved UI geometry and opaque controller annotations shared by forms and containers. */
public class UiScene {
    private final Node root;

    public UiScene(final Node root) {
        this.root = root;
    }

    public Node root() {
        return root;
    }

    private static final Set<String> TYPES = Set.of("screen", "panel", "label", "image", "button", "toggle",
        "stack_panel", "grid", "scroll_view", "scrollbar_box", "scroll_track", "collection_panel", "factory", "custom",
        "slider", "slider_box", "edit_box", "input_panel");

    /** Matches the core scene bound; the accepted 549-slot CubeCraft EggWars shop resolves to 15,296 nodes. */
    public static final int MAX_NODES = 1 << 15;

    public static UiScene parse(final String json, final Set<String> renderers) {
        return parse(JsonParser.parseString(json).getAsJsonObject(), (name, properties) -> renderers.contains(name));
    }

    public static UiScene parse(final JsonObject scene, final BiPredicate<String, JsonObject> renderers) {
        final int format = scene.get("format").getAsBigDecimal().intValueExact();
        if (format != 1 && format != 2) throw new IllegalArgumentException("Unsupported native UI format");
        final JsonObject root = scene.getAsJsonObject("root");
        return new UiScene(node(root, 0, new ControlPath(string(root, "name", "")), true, renderers));
    }

    public static void validateVisibleControls(final Node node, final BiPredicate<String, JsonObject> renderers) {
        validateVisibleControls(node, 0, new ControlPath(node.name()), renderers);
    }

    private static void validateVisibleControls(final Node node, final int depth, final ControlPath path, final BiPredicate<String, JsonObject> renderers) {
        if (!node.flag("visible", true) || node.flag("ignored", false)) return;
        path.check(depth, node.type(), node.properties, renderers);
        for (int i = 0; i < node.children().size(); i++) {
            path.indices[depth] = i;
            validateVisibleControls(node.children().get(i), depth + 1, path, renderers);
        }
    }

    // One stack per traversal. Only build a diagnostic on failure. Child indices disambiguate repeated grid
    // templates without logging labels, bound text, texture URLs or the server-supplied scene.
    private static final class ControlPath {
        private final String host;
        private final int[] indices = new int[65];
        private int count;

        private ControlPath(final String host) {
            this.host = host;
        }

        private void check(final int depth, final String type, final JsonObject properties, final BiPredicate<String, JsonObject> renderers) {
            final boolean custom = type.equals("custom");
            final String renderer = custom ? string(properties, "renderer", "") : "";
            if (TYPES.contains(type) && (!custom || renderers.test(renderer, properties))) return;
            final StringBuilder path = new StringBuilder("root");
            for (int i = 0; i < depth; i++) path.append("/children[").append(this.indices[i]).append(']');
            throw new IllegalArgumentException("Unsupported native UI control " + identifier(type)
                    + (custom ? " renderer=" + identifier(renderer) : "") + " host=" + identifier(this.host) + " path=" + path);
        }

        private static String identifier(final String value) {
            return value != null && value.length() <= 96 && value.matches("[a-zA-Z0-9_.-]+") ? value : "<unknown>";
        }
    }

    private static Node node(final JsonObject value, final int depth, final ControlPath path, final boolean inheritedVisible,
                             final BiPredicate<String, JsonObject> renderers) {
        if (depth >= path.indices.length || ++path.count > MAX_NODES) throw new IllegalArgumentException("Native UI scene exceeds layout limits");
        final String type = string(value, "type", "panel");
        final boolean visible = inheritedVisible && flag(value, "visible", true) && !flag(value, "ignored", false);
        if (visible) path.check(depth, type, value, renderers);
        final List<Node> children = new ArrayList<>();
        if (value.has("children")) for (final JsonElement child : value.getAsJsonArray("children")) {
            path.indices[depth] = children.size();
            children.add(node(child.getAsJsonObject(), depth + 1, path, visible, renderers));
        }
        // The JSON parser created this tree exclusively for this scene. Transfer its properties
        // after constructing the children rather than duplicating every nested property.
        final JsonObject properties = value;
        properties.remove("children");
        final int action = value.has("action") ? value.get("action").getAsBigDecimal().intValueExact() : Integer.MIN_VALUE;
        return new Node(string(value, "name", ""), type, properties, List.copyOf(children), action);
    }

    public static String string(final JsonObject properties, final String key, final String fallback) {
        return string(properties.get(key), fallback);
    }

    private static String string(final JsonElement value, final String fallback) {
        return value == null || !value.isJsonPrimitive() ? fallback : value.getAsString();
    }

    public static boolean flag(final JsonObject properties, final String key, final boolean fallback) {
        return flag(properties.get(key), fallback);
    }

    private static boolean flag(final JsonElement value, final boolean fallback) {
        if (value == null || !value.isJsonPrimitive()) return fallback;
        final var primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (!primitive.isNumber()) return fallback;
        // Native component readers accept JsonCpp signed/unsigned integers, but not real values.
        final String encoded = primitive.getAsString();
        if (encoded.indexOf('.') >= 0 || encoded.indexOf('e') >= 0 || encoded.indexOf('E') >= 0) return fallback;
        // Up to 18 digits always fit the signed 64-bit range, so only the zero test remains. Longer or unusual text
        // takes the exact BigInteger path.
        final int start = !encoded.isEmpty() && (encoded.charAt(0) == '-' || encoded.charAt(0) == '+') ? 1 : 0;
        if (encoded.length() > start && encoded.length() - start <= 18) {
            boolean nonzero = false, digits = true;
            for (int index = start; index < encoded.length() && digits; index++) {
                final char character = encoded.charAt(index);
                digits = character >= '0' && character <= '9';
                nonzero |= character != '0';
            }
            if (digits) return nonzero;
        }
        try {
            final BigInteger integer = new BigInteger(encoded);
            if (integer.bitLength() > (integer.signum() < 0 ? 63 : 64)) return fallback;
            return integer.signum() != 0;
        } catch (final NumberFormatException invalid) {
            return fallback;
        }
    }

    /**
     * A node's properties. Layout, input and drawing read the same properties of thousands of nodes on every pass, and
     * Gson's tree map compares strings on each read, so reads go through a hash index built on first use. Replace a
     * property with {@link #set} so the index follows; added or removed keys also rebuild it.
     */
    public record Node(String name, String type, JsonObject properties, List<Node> children, int action, PropertyIndex index) {
        public Node(final String name, final String type, final JsonObject properties, final List<Node> children, final int action) {
            this(name, type, properties, children, action, new PropertyIndex());
        }

        public boolean has(final String key) {
            return this.get(key) != null;
        }

        /**
         * The mutable property object. A caller may change it, so the hash index is rebuilt on the next read. Read
         * single properties with {@link #get}, {@link #string}, {@link #number} or {@link #flag} instead.
         */
        @Override
        public JsonObject properties() {
            this.index.invalidate();
            return this.properties;
        }

        /** The property's value, or {@code null}. */
        public JsonElement get(final String key) {
            return this.index.get(this.properties, key);
        }

        public void set(final String key, final boolean value) {
            this.set(key, new JsonPrimitive(value));
        }

        public void set(final String key, final Number value) {
            this.set(key, new JsonPrimitive(value));
        }

        private void set(final String key, final JsonPrimitive value) {
            // Button and visibility passes rewrite the same state on every frame.
            if (value.equals(this.get(key))) return;
            this.properties.add(key, value);
            this.index.put(this.properties, key, value);
        }

        public String string(final String key, final String fallback) {
            return UiScene.string(this.get(key), fallback);
        }

        public float number(final String key, final float fallback) {
            final JsonElement value = this.get(key);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return fallback;
            final float result = value.getAsFloat();
            if (!Float.isFinite(result)) throw new IllegalArgumentException("Non-finite native UI property");
            return result;
        }

        public boolean flag(final String key, final boolean fallback) {
            return UiScene.flag(this.get(key), fallback);
        }

        public boolean interactive() {
            return this.type.equals("toggle") || this.action != Integer.MIN_VALUE || this.has("input") || this.has("command")
                || this.has("recipe_actions") || this.has("inventory_actions") || this.has("inventory_command") || this.has("url");
        }

        public boolean scroll() {
            return this.type.equals("scroll_view");
        }
    }

    /** Lazily hashed view of one node's properties. It never takes part in node equality. */
    public static final class PropertyIndex {
        private Map<String, JsonElement> values;

        JsonElement get(final JsonObject properties, final String key) {
            Map<String, JsonElement> values = this.values;
            if (values == null || values.size() != properties.size()) {
                values = HashMap.newHashMap(properties.size());
                for (final var entry : properties.entrySet()) values.put(entry.getKey(), entry.getValue());
                this.values = values;
            }
            return values.get(key);
        }

        void invalidate() {
            this.values = null;
        }

        void put(final JsonObject properties, final String key, final JsonElement value) {
            if (this.values != null && this.values.size() + (this.values.containsKey(key) ? 0 : 1) == properties.size())
                this.values.put(key, value);
            else this.values = null;
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof PropertyIndex;
        }

        @Override
        public int hashCode() {
            return 0;
        }

        @Override
        public String toString() {
            return "PropertyIndex";
        }
    }
}
