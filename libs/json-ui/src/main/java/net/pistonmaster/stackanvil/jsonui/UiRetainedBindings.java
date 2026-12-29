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
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * State of a long-lived view between resolutions. Native UI evaluates a binding with
 * {@code "binding_condition": "visibility_changed"} only when its control's visibility changes, so the bound
 * property keeps its last value otherwise. Accepted HUD packs use this to remember the last title that matched
 * a panel while unrelated titles arrive. A {@code "once"} binding keeps its first evaluated value for the
 * control's lifetime. A new state object is a new set of controls.
 */
public final class UiRetainedBindings {

    static final int MAX_CONTROLS = 4096;
    static final int MAX_VALUES = 256;

    private final SortedMap<String, Control> controls = new TreeMap<>();
    // A scan cache only. A deserialized snapshot can recover row lifetimes from its existing control keys.
    private final Map<CollectionKey, Integer> collectionSizes = new HashMap<>();

    public Control get(final String key) {
        return this.controls.get(key);
    }

    public void put(final String key, final Control control) {
        if (this.controls.size() >= MAX_CONTROLS && !this.controls.containsKey(key)) {
            return;
        }
        this.controls.put(key, control);
    }

    /** A hidden panel skips expansion. Re-arm only its visible descendants without consuming any bindings. */
    public void hide(final Descendants descendants) {
        for (final var entry : this.controls.tailMap(descendants.prefix()).entrySet()) {
            if (!entry.getKey().startsWith(descendants.prefix())) {
                break;
            }
            final Control control = entry.getValue();
            if (control.visible() && descendants.contains(entry.getKey())) {
                entry.setValue(new Control(false, control.values(), control.once()));
            }
        }
    }

    /** Removed rows lose their bindings; rows outside a render window still belong to the collection. */
    public void resizeCollection(final String path, final String collection, final Scope parent,
                          final String factorySuffix, final int size) {
        final var owner = new CollectionKey(path, collection, parent, factorySuffix);
        final Integer previous = this.collectionSizes.get(owner);
        if (this.collectionSizes.size() < MAX_CONTROLS || previous != null) {
            this.collectionSizes.put(owner, size);
        }
        if (this.controls.isEmpty() || previous != null && previous <= size) {
            return;
        }
        this.controls.keySet().removeIf(removedRows(path, collection, parent, factorySuffix, size));
    }

    /** Whether a control key belongs to a row that resizing the collection to {@code size} rows removes. */
    public static Predicate<String> removedRows(final String path, final String collection, final Scope parent,
                                                final String factorySuffix, final int size) {
        return UiProgram.removedRows(path, collection, String.valueOf(parent), factorySuffix, size);
    }

    /** A snapshot of the retained state, so a frontend resolves the next scene from the same state as the backend. */
    public JsonObject toJson() {
        final JsonObject result = new JsonObject();
        this.controls.entrySet().forEach(entry -> {
            final JsonObject control = new JsonObject();
            control.addProperty("visible", entry.getValue().visible());
            final JsonObject values = new JsonObject();
            entry.getValue().values().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(value -> values.add(value.getKey(), value.getValue().deepCopy()));
            control.add("values", values);
            final JsonObject once = new JsonObject();
            entry.getValue().once().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(value -> once.add(value.getKey(), value.getValue().deepCopy()));
            control.add("once", once);
            result.add(entry.getKey(), control);
        });
        return result;
    }

    public static UiRetainedBindings fromJson(final JsonObject snapshot) {
        if (snapshot.size() > MAX_CONTROLS) {
            throw new IllegalArgumentException("Too many retained UI controls");
        }
        final UiRetainedBindings result = new UiRetainedBindings();
        for (final Map.Entry<String, JsonElement> entry : snapshot.entrySet()) {
            final JsonObject control = entry.getValue().getAsJsonObject();
            final Map<String, JsonElement> values = new HashMap<>();
            control.getAsJsonObject("values").entrySet().forEach(value -> values.put(value.getKey(), value.getValue().deepCopy()));
            final Map<String, JsonElement> once = new HashMap<>();
            final JsonObject evaluated = control.has("once") ? control.getAsJsonObject("once") : new JsonObject();
            if (values.size() > MAX_VALUES || evaluated.size() > MAX_VALUES) {
                throw new IllegalArgumentException("Too many retained UI values");
            }
            evaluated.entrySet().forEach(value -> once.put(value.getKey(), value.getValue().deepCopy()));
            result.controls.put(entry.getKey(), new Control(control.getAsJsonPrimitive("visible").getAsBoolean(), values, once));
        }
        return result;
    }

    // Row scopes include their parent. A panel outside a collection or factory covers all its instances.
    public record Scope(String collection, int index, Scope parent) {}

    public record Descendants(String prefix, String scope, String factorySuffix) {

        boolean contains(final String key) {
            return key.startsWith(this.prefix) && key.contains(this.scope) && key.endsWith(this.factorySuffix);
        }

    }

    /** The last evaluated visibility, visibility-conditioned values and consumed once values of a control. */
    public record Control(boolean visible, Map<String, JsonElement> values, Map<String, JsonElement> once) {

        public Control {
            values = Map.copyOf(values);
            once = Map.copyOf(once);
        }

        static Control created() {
            // A new control has not been shown, so its first visible evaluation is a visibility change.
            return new Control(false, new HashMap<>(), new HashMap<>());
        }

    }

    private record CollectionKey(String path, String collection, Scope parent, String factorySuffix) {
    }

}
