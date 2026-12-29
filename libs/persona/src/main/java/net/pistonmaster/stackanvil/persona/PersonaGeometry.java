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

package net.pistonmaster.stackanvil.persona;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Maps source UVs and joins surfaces while retaining the equipped skeleton's pose. */
public final class PersonaGeometry {
    private PersonaGeometry() {}

    static boolean includes(final JsonObject source, final int sideMask) {
        if (!source.has("side")) return true;
        return switch (source.get("side").getAsString()) {
            case "left" -> (sideMask & 1) != 0;
            case "right" -> (sideMask & 2) != 0;
            default -> true;
        };
    }

    static boolean includes(final JsonObject geometry, final JsonObject bone, final int sideMask)
            throws IOException {
        if (sideMask == 3) return true;
        final Map<String, JsonObject> bones = new LinkedHashMap<>();
        for (final var element : geometry.getAsJsonArray("bones")) {
            final JsonObject node = element.getAsJsonObject();
            bones.put(node.get("name").getAsString().toLowerCase(Locale.ROOT), node);
        }
        String name = bone.get("name").getAsString().toLowerCase(Locale.ROOT);
        final Set<String> visited = new HashSet<>();
        while (name != null) {
            if (!visited.add(name))
                throw new IOException("A persona piece has a cyclic bone hierarchy");
            if (name.startsWith("left")) return (sideMask & 1) != 0;
            if (name.startsWith("right")) return (sideMask & 2) != 0;
            final JsonObject node = bones.get(name);
            name =
                    node != null && node.has("parent")
                            ? node.get("parent").getAsString().toLowerCase(Locale.ROOT)
                            : null;
        }
        return true;
    }

    public static JsonObject canonical(final JsonObject source) {
        final JsonObject bone = source.deepCopy();
        bone.addProperty("name", bone.get("name").getAsString().toLowerCase(Locale.ROOT));
        if (bone.has("parent"))
            bone.addProperty("parent", bone.get("parent").getAsString().toLowerCase(Locale.ROOT));
        return bone;
    }

    public static void merge(final Map<String, JsonObject> bones, final JsonObject incoming)
            throws IOException {
        final String name = incoming.get("name").getAsString();
        final JsonObject target = bones.get(name);
        if (target == null) {
            bones.put(name, incoming);
            return;
        }
        // The skeleton merges first and owns the hierarchy. Older Marketplace pieces carry their own
        // pose chain, such as body under hip instead of waist, which the equipped skeleton replaces
        // like the pivots below.
        for (final var entry : incoming.entrySet()) {
            final String property = entry.getKey();
            if (property.equals("cubes")) {
                if (!target.has(property)) target.add(property, new JsonArray());
                incoming.getAsJsonArray(property).forEach(target.getAsJsonArray(property)::add);
            } else if (property.equals("poly_mesh")) {
                if (!target.has(property)) target.add(property, entry.getValue());
                else join(target.getAsJsonObject(property), entry.getValue().getAsJsonObject());
            } else if (property.equals("locators")) {
                if (!target.has(property)) target.add(property, new JsonObject());
                for (final var locator : entry.getValue().getAsJsonObject().entrySet())
                    if (!target.getAsJsonObject(property).has(locator.getKey()))
                        target.getAsJsonObject(property).add(locator.getKey(), locator.getValue());
            } else if (!target.has(property)) target.add(property, entry.getValue());
        }
    }

    private static void join(final JsonObject target, final JsonObject incoming)
            throws IOException {
        if (!target.get("normalized_uvs").equals(incoming.get("normalized_uvs")))
            throw new IOException("Persona polygon meshes have incompatible UV coordinates");
        final String[] attributes = {"positions", "normals", "uvs"};
        final int[] offsets = new int[attributes.length];
        for (int index = 0; index < attributes.length; index++) {
            final String attribute = attributes[index];
            offsets[index] = target.getAsJsonArray(attribute).size();
        }
        final JsonArray polygons = polygons(target);
        for (final var element : polygons(incoming)) {
            final JsonArray polygon = element.getAsJsonArray();
            for (final var vertex : polygon) {
                final JsonArray indices = vertex.getAsJsonArray();
                if (indices.size() != offsets.length)
                    throw new IOException("Invalid persona polygon indices");
                for (int index = 0; index < offsets.length; index++)
                    indices.set(
                            index,
                            new JsonPrimitive(indices.get(index).getAsInt() + offsets[index]));
            }
            polygons.add(polygon);
        }
        target.add("polys", polygons);
        for (final String attribute : attributes)
            incoming.getAsJsonArray(attribute).forEach(target.getAsJsonArray(attribute)::add);
        if (incoming.has("average_normals") && incoming.get("average_normals").getAsBoolean())
            target.addProperty("average_normals", true);
    }

    private static JsonArray polygons(final JsonObject mesh) throws IOException {
        final var value = mesh.get("polys");
        if (value.isJsonArray()) return value.getAsJsonArray().deepCopy();
        final int size =
                switch (value.getAsString()) {
                    case "tri_list" -> 3;
                    case "quad_list" -> 4;
                    default -> throw new IOException("Unknown persona polygon topology");
                };
        final int count = mesh.getAsJsonArray("positions").size();
        if (count % size != 0
                || mesh.getAsJsonArray("normals").size() != count
                || mesh.getAsJsonArray("uvs").size() != count)
            throw new IOException("Invalid persona polygon topology");
        final JsonArray result = new JsonArray();
        for (int start = 0; start < count; start += size) {
            final JsonArray polygon = new JsonArray();
            for (int offset = 0; offset < size; offset++) {
                final JsonArray indices = new JsonArray();
                for (int index = 0; index < 3; index++) indices.add(start + offset);
                polygon.add(indices);
            }
            result.add(polygon);
        }
        return result;
    }

    public static void mapUvs(
            final JsonObject bone,
            final int width,
            final int height,
            final int x,
            final int y,
            final int atlasSize)
            throws IOException {
        mapUvs(bone, width, height, x, y, atlasSize, atlasSize);
    }

    public static void mapUvs(
            final JsonObject bone,
            final int width,
            final int height,
            final int x,
            final int y,
            final int atlasWidth,
            final int atlasHeight)
            throws IOException {
        if (bone.has("cubes"))
            for (final var element : bone.getAsJsonArray("cubes")) {
                final JsonObject cube = element.getAsJsonObject();
                if (!cube.has("uv")) continue;
                if (cube.get("uv").isJsonArray()) offset(cube.getAsJsonArray("uv"), x, y);
                else
                    for (final var face : cube.getAsJsonObject("uv").entrySet())
                        offset(face.getValue().getAsJsonObject().getAsJsonArray("uv"), x, y);
            }
        if (!bone.has("poly_mesh")) return;
        final JsonObject mesh = bone.getAsJsonObject("poly_mesh");
        final boolean normalized =
                mesh.has("normalized_uvs") && mesh.get("normalized_uvs").getAsBoolean();
        for (final var element : mesh.getAsJsonArray("uvs")) {
            final JsonArray uv = element.getAsJsonArray();
            final float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat();
            uv.set(0, new JsonPrimitive((x + u * (normalized ? width : 1)) / atlasWidth));
            uv.set(
                    1,
                    new JsonPrimitive(
                            1F - (y + height - v * (normalized ? height : 1)) / atlasHeight));
        }
        mesh.addProperty("normalized_uvs", true);
    }

    private static void offset(final JsonArray uv, final int x, final int y) throws IOException {
        if (uv == null || uv.size() != 2)
            throw new IOException("A persona cube has invalid UV coordinates");
        uv.set(0, new JsonPrimitive(uv.get(0).getAsFloat() + x));
        uv.set(1, new JsonPrimitive(uv.get(1).getAsFloat() + y));
    }
}
