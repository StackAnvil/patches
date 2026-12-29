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

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Binds locally composed body layers and equipped geometry to native animated texture groups. */
public final class PersonaAssembler {
    private PersonaAssembler() {}

    public static PersonaModel.Converted assemble(
            final PersonaModel.Converted preview,
            final PersonaStyle slot,
            final Map<String, ? extends PersonaPack> packs)
            throws IOException {
        if (packs.isEmpty()) return preview;
        final var skinColor = PersonaTint.skinColor(slot, packs);
        final var composed = PersonaFace.assemble(preview, slot, packs);
        final JsonObject geometry = JsonParser.parseString(composed.geometry()).getAsJsonObject();
        final JsonArray models = geometry.getAsJsonArray("minecraft:geometry");
        final JsonObject patch = JsonParser.parseString(composed.resourcePatch()).getAsJsonObject();
        final JsonObject bindings = patch.getAsJsonObject("geometry");
        final Map<Integer, PersonaAnimationAtlas> atlases = new LinkedHashMap<>();
        final List<Surface> surfaces = new ArrayList<>();
        final List<PersonaModel.Animation> animations = new ArrayList<>();
        for (final var animation : composed.animations()) {
            if (animation.type() == 1) {
                animations.add(animation);
                continue;
            }
            final int type = animation.type(), size = type == 3 ? 128 : 32;
            final String binding = binding(type), identifier = bindings.get(binding).getAsString();
            JsonObject model = null;
            for (int index = models.size() - 1; index >= 0; index--) {
                final JsonObject candidate = models.get(index).getAsJsonObject();
                if (candidate
                        .getAsJsonObject("description")
                        .get("identifier")
                        .getAsString()
                        .equals(identifier)) {
                    model = candidate;
                    models.remove(index);
                    break;
                }
            }
            if (model == null)
                throw new IOException("An animated persona texture is missing its model");
            final var atlas =
                    atlases.computeIfAbsent(
                            type, ignored -> new PersonaAnimationAtlas(size));
            final var tile = atlas.add(identifier, animation.image(), (int) animation.frames());
            surfaces.add(new Surface(model, tile, type, 3, false));
        }
        for (final var pack : packs.values()) {
            final var geometries = PersonaSources.geometries(pack);
            final var equipped = slot.recipes(pack);
            final List<JsonObject> recipes =
                    equipped.isEmpty() ? List.of(new JsonObject()) : equipped;
            for (final var asset :
                    PersonaSources.read(
                            pack,
                            source ->
                                    source.has("geometry")
                                            && source.has("animated")
                                            && source.get("animated").getAsBoolean()
                                            && slot.matches(source)
                                            && recipes.stream()
                                                    .anyMatch(
                                                            recipe ->
                                                                    PersonaGeometry.includes(
                                                                            source,
                                                                            side(recipe))))) {
                for (final var recipe : recipes) {
                    final JsonObject source = asset.source();
                    final int sideMask = side(recipe);
                    if (!PersonaGeometry.includes(source, sideMask)) continue;
                    final int size = asset.image().getWidth(), type = size == 32 ? 2 : 3;
                    PersonaAnimationAtlas.validate(
                            asset.image(), asset.frames(), type == 2 ? 32 : 128);
                    final var atlas =
                            atlases.computeIfAbsent(
                                    type, ignored -> new PersonaAnimationAtlas(size));
                    final var tile =
                            atlas.add(
                                    pack.id()
                                            + "/"
                                            + source.get("texture").getAsString()
                                            + "/"
                                            + recipe,
                                    PersonaTint.apply(
                                            asset,
                                            PersonaTint.palette(
                                                    asset, slot, recipe, skinColor)),
                                    asset.frames());
                    final JsonObject model = geometries.get(source.get("geometry").getAsString());
                    if (model == null)
                        throw new IOException("A persona animation is missing its geometry");
                    surfaces.add(new Surface(model, tile, type, sideMask, true));
                }
            }
        }
        if (surfaces.isEmpty()) return composed;
        final Map<String, JsonObject> body = new LinkedHashMap<>();
        models.get(0)
                .getAsJsonObject()
                .getAsJsonArray("bones")
                .forEach(
                        element -> {
                            final JsonObject bone = element.getAsJsonObject();
                            body.put(bone.get("name").getAsString(), bone);
                        });
        for (final var entry : atlases.entrySet()) {
            final int type = entry.getKey();
            final var atlas = entry.getValue();
            final Map<String, JsonObject> animated = new LinkedHashMap<>();
            for (final var bone : body.values()) {
                final JsonObject pose = bone.deepCopy();
                pose.remove("poly_mesh");
                pose.remove("cubes");
                animated.put(pose.get("name").getAsString(), pose);
            }
            for (final var surface : surfaces) {
                if (surface.type() != type) continue;
                for (final var element : surface.geometry().getAsJsonArray("bones")) {
                    if (!PersonaGeometry.includes(
                            surface.geometry(), element.getAsJsonObject(), surface.sideMask()))
                        continue;
                    final JsonObject incoming =
                            PersonaGeometry.canonical(element.getAsJsonObject());
                    final String name = incoming.get("name").getAsString();
                    if (!incoming.has("cubes") && !incoming.has("poly_mesh")) continue;
                    if (surface.replacesStatic() && body.containsKey(name)) {
                        body.get(name).remove("poly_mesh");
                        body.get(name).remove("cubes");
                    }
                    PersonaGeometry.mapUvs(
                            incoming,
                            surface.tile().image().getWidth(),
                            surface.tile().height(),
                            surface.tile().x(),
                            0,
                            atlas.width(),
                            atlas.height());
                    PersonaGeometry.merge(animated, incoming);
                }
            }
            final String identifier = "geometry.persona." + binding(type);
            final JsonObject model = new JsonObject(), description = new JsonObject();
            description.addProperty("identifier", identifier);
            description.addProperty("texture_width", atlas.width());
            description.addProperty("texture_height", atlas.height());
            model.add("description", description);
            final JsonArray bones = new JsonArray();
            animated.values().forEach(bones::add);
            model.add("bones", bones);
            models.add(model);
            bindings.addProperty(binding(type), identifier);
            animations.add(new PersonaModel.Animation(atlas.image(), type, atlas.frames(), 0));
        }
        return new PersonaModel.Converted(
                composed.atlas(), geometry.toString(), patch.toString(), List.copyOf(animations));
    }

    private static int side(final JsonObject recipe) {
        return recipe.has("id")
                ? PersonaStyle.sideMask(recipe.get("id").getAsString())
                : 3;
    }

    private static String binding(final int type) {
        return type == 2 ? "animated_32x32" : "animated_128x128";
    }

    private record Surface(
            JsonObject geometry,
            PersonaAnimationAtlas.Tile tile,
            int type,
            int sideMask,
            boolean replacesStatic) {}
}
