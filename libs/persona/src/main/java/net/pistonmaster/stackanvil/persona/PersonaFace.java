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
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Composes equipped face layers and binds the extracted head and hat meshes to their strip. */
public final class PersonaFace {
    private PersonaFace() {}

    public static PersonaModel.Converted assemble(
            final PersonaModel.Converted preview,
            final PersonaStyle slot,
            final Map<String, ? extends PersonaPack> packs)
            throws IOException {
        final var skinColor = PersonaTint.skinColor(slot, packs);
        final List<Layer> layers = new ArrayList<>();
        final Map<String, JsonObject> meshes = new LinkedHashMap<>();
        int size = 32, frames = 1;
        for (final var pack : packs.values()) {
            final var recipes = slot.recipes(pack);
            for (final var texture :
                    PersonaSources.read(
                            pack,
                            source ->
                                    source.has("use_face_uv")
                                            && source.get("use_face_uv").getAsBoolean()
                                            && slot.matches(source))) {
                if (recipes.size() != 1)
                    throw new IOException("A face piece has an ambiguous recipe");
                final int height = texture.image().getHeight() / texture.frames();
                if (texture.image().getWidth() != height)
                    throw new IOException("A persona face source must contain square frames");
                size = Math.max(size, height);
                frames = Math.max(frames, texture.frames());
                final String type = texture.metadata().get("piece_type").getAsString();
                layers.add(
                        new Layer(
                                texture,
                                PersonaTint.palette(
                                        texture, slot, recipes.getFirst(), skinColor),
                                pack.order(type)));
            }
            for (final var file : pack.files().entrySet()) {
                if (!file.getKey().endsWith(".meta.json")) continue;
                final JsonObject meta =
                        JsonParser.parseString(new String(file.getValue(), StandardCharsets.UTF_8))
                                .getAsJsonObject();
                if (!meta.has("piece_type")
                        || !"persona_body".equals(meta.get("piece_type").getAsString())) continue;
                final var geometries = PersonaSources.geometries(pack);
                for (final var entry : meta.getAsJsonArray("geometry_sources")) {
                    final JsonObject source = entry.getAsJsonObject();
                    if (!source.has("is_face")
                            || !source.get("is_face").getAsBoolean()
                            || !slot.matches(source)) continue;
                    final JsonObject model = geometries.get(source.get("geometry").getAsString());
                    if (model == null)
                        throw new IOException("The character is missing its face geometry");
                    for (final var bone : model.getAsJsonArray("bones")) {
                        final JsonObject mesh = bone.getAsJsonObject().deepCopy();
                        final String name = mesh.get("name").getAsString().toLowerCase(Locale.ROOT);
                        mesh.addProperty("name", name);
                        if (mesh.has("parent"))
                            mesh.addProperty(
                                    "parent",
                                    mesh.get("parent").getAsString().toLowerCase(Locale.ROOT));
                        if (meshes.putIfAbsent(name, mesh) != null)
                            throw new IOException("The character has conflicting face meshes");
                    }
                }
            }
        }
        if (layers.isEmpty()) return preview;
        if (meshes.isEmpty())
            throw new IOException("The character is missing its base face geometry");
        if (size > 1024 || (long) size * size * frames > 4 * 1024 * 1024)
            throw new IOException("The assembled face texture is too large");
        layers.sort(Comparator.comparingInt(Layer::order));
        final BufferedImage strip =
                new BufferedImage(size, size * frames, BufferedImage.TYPE_INT_ARGB);
        for (final var layer : layers) {
            final var texture = layer.texture();
            final int sourceSize = texture.image().getWidth();
            for (int frame = 0; frame < frames; frame++)
                for (int y = 0; y < size; y++) {
                    final int sy =
                            (int) (((y + 0.5F) / size) * sourceSize)
                                    + frame % texture.frames() * sourceSize;
                    for (int x = 0; x < size; x++) {
                        final int sx = (int) (((x + 0.5F) / size) * sourceSize);
                        strip.setRGB(
                                x,
                                frame * size + y,
                                PersonaTint.blend(
                                        strip.getRGB(x, frame * size + y),
                                        texture.image().getRGB(sx, sy),
                                        texture.tintMap() == null
                                                ? 0
                                                : texture.tintMap().getRGB(sx, sy),
                                        layer.palette().authored(),
                                        layer.palette().selected()));
                    }
                }
        }
        final JsonObject document = JsonParser.parseString(preview.geometry()).getAsJsonObject();
        final JsonArray models = document.getAsJsonArray("minecraft:geometry");
        final JsonArray bones = new JsonArray();
        for (final var entry : models.get(0).getAsJsonObject().getAsJsonArray("bones")) {
            final JsonObject bodyBone = entry.getAsJsonObject(), pose = bodyBone.deepCopy();
            final String name = bodyBone.get("name").getAsString();
            pose.remove("poly_mesh");
            pose.remove("cubes");
            if (meshes.containsKey(name)) {
                bones.add(meshes.remove(name));
                bodyBone.remove("poly_mesh");
                bodyBone.remove("cubes");
            } else bones.add(pose);
        }
        meshes.values().forEach(bones::add);
        final String identifier = "geometry.persona.face";
        final JsonObject model = new JsonObject(), description = new JsonObject();
        description.addProperty("identifier", identifier);
        description.addProperty("texture_width", size);
        description.addProperty("texture_height", size);
        model.add("description", description);
        model.add("bones", bones);
        models.add(model);
        final JsonObject patch = JsonParser.parseString(preview.resourcePatch()).getAsJsonObject();
        patch.getAsJsonObject("geometry").addProperty("animated_face", identifier);
        final List<PersonaModel.Animation> animations = new ArrayList<>(preview.animations());
        animations.add(new PersonaModel.Animation(strip, 1, frames, frames == 2 ? 1 : 0));
        return new PersonaModel.Converted(
                preview.atlas(), document.toString(), patch.toString(), List.copyOf(animations));
    }

    private record Layer(
            PersonaSources.Texture texture, PersonaTint.Palette palette, int order) {}
}
