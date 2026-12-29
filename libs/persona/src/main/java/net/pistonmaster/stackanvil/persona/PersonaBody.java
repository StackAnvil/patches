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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the equipped skeleton, body zones and static piece surfaces from licensed assets. */
public final class PersonaBody {
    private PersonaBody() {}

    /** A host-supplied cape with its normalized model and attachment rules. */
    public interface Cape {
        BufferedImage image() throws IOException;

        void bind(Map<String, JsonObject> bones, JsonObject model, int x, int y, int atlasSize)
                throws IOException;
    }

    public static PersonaModel.Converted assemble(
            final PersonaStyle slot,
            final Map<String, ? extends PersonaPack> packs,
            final Cape cape,
            final JsonObject capeModel)
            throws IOException {
        final var skinColor = PersonaTint.skinColor(slot, packs);
        final List<Piece> pieces = new ArrayList<>();
        for (final var pack : packs.values()) {
            final var recipes = slot.recipes(pack);
            if (recipes.isEmpty()) throw new IOException("A persona pack has no equipped recipe");
            for (final var metadata : PersonaSources.metadata(pack)) {
                if ("persona_capes".equals(metadata.get("piece_type").getAsString())) continue;
                pieces.add(
                        new Piece(
                                pack,
                                metadata,
                                recipes,
                                pack.order(
                                        metadata.get("piece_type").getAsString())));
            }
        }
        pieces.sort(
                Comparator.comparingInt(Piece::order).thenComparing(piece -> piece.pack().id()));
        final List<Layer> layers = new ArrayList<>();
        final List<Surface> surfaces = new ArrayList<>();
        boolean skeleton = false, body = false;
        int bodySize = 128, bodyFrames = 1;
        BufferedImage clothingMap = null;
        for (final var piece : pieces) {
            final String type = piece.metadata().get("piece_type").getAsString();
            skeleton |= type.equals("persona_skeleton");
            body |= type.equals("persona_body");
            if (type.equals("persona_body") && piece.metadata().has("clothing_map")) {
                final String path = piece.metadata().get("clothing_map").getAsString();
                clothingMap = piece.pack().mask(path);
            }
            final var textures =
                    PersonaSources.read(
                            piece.pack(),
                            source ->
                                    slot.matches(source)
                                            && piece.matchesSide(source));
            for (final var texture : textures) {
                if (!texture.metadata().equals(piece.metadata())
                        || texture.face()
                        || texture.source().has("geometry")) continue;
                if (texture.frames() > 1)
                    PersonaAnimationAtlas.validate(texture.image(), texture.frames(), 128);
                bodyFrames = Math.max(bodyFrames, texture.frames());
                if (piece.recipes().size() != 1)
                    throw new IOException("A body texture has an ambiguous recipe");
                final int size = texture.image().getWidth();
                if (size != texture.image().getHeight() / texture.frames())
                    throw new IOException("A shared body texture must be square");
                bodySize = Math.max(bodySize, size);
                layers.add(
                        new Layer(
                                texture,
                                PersonaTint.palette(
                                        texture, slot, piece.recipes().getFirst(), skinColor)));
            }
            if (!piece.metadata().has("geometry_sources")) continue;
            final var geometries = PersonaSources.geometries(piece.pack());
            for (final var element : piece.metadata().getAsJsonArray("geometry_sources")) {
                final JsonObject source = element.getAsJsonObject();
                if (!slot.matches(source)
                        || source.has("is_face") && source.get("is_face").getAsBoolean()) continue;
                final JsonObject geometry = geometries.get(source.get("geometry").getAsString());
                if (geometry == null)
                    throw new IOException("A persona piece is missing its geometry");
                for (final var recipe : piece.recipes()) {
                    final int side =
                            PersonaStyle.sideMask(recipe.get("id").getAsString());
                    if (!PersonaGeometry.includes(source, side)) continue;
                    PersonaSources.Texture texture = null;
                    if (source.has("texture")) {
                        texture =
                                textures.stream()
                                        .filter(
                                                candidate ->
                                                        candidate
                                                                        .metadata()
                                                                        .equals(piece.metadata())
                                                                && candidate
                                                                        .source()
                                                                        .equals(source))
                                        .findFirst()
                                        .orElseThrow(
                                                () ->
                                                        new IOException(
                                                                "A persona geometry source has no"
                                                                        + " texture"));
                    }
                    surfaces.add(new Surface(piece, source, geometry, texture, recipe, side));
                }
            }
        }
        if (!skeleton || !body || layers.isEmpty())
            throw new IOException("The character is missing its skeleton, body or skin textures");
        if (bodySize > 1024) throw new IOException("The persona body texture is too large");
        if (bodyFrames > 1 && bodySize != 128)
            throw new IOException("An animated shared body texture needs 128-pixel layers");
        final BufferedImage composed = compose(layers, bodySize, clothingMap, bodyFrames);
        final BufferedImage bodyTexture = composed.getSubimage(0, 0, bodySize, bodySize);
        final BufferedImage bodyStrip = bodyFrames > 1 ? composed : null;
        final Map<String, BufferedImage> images = new LinkedHashMap<>();
        images.put("body", bodyTexture);
        for (final var surface : surfaces)
            if (surface.texture() != null
                    && surface.texture().frames() == 1
                    && !images.containsKey(surface.tileId()))
                images.put(
                        surface.tileId(),
                        PersonaTint.apply(
                                surface.texture(),
                                PersonaTint.palette(
                                        surface.texture(), slot, surface.recipe(), skinColor)));
        if (cape != null) images.put("cape", cape.image());
        final Map<String, Tile> tiles = pack(images);
        final int atlasSize = tiles.values().iterator().next().atlasSize();
        final BufferedImage atlas =
                new BufferedImage(atlasSize, atlasSize, BufferedImage.TYPE_INT_ARGB);
        for (final var tile : tiles.values()) {
            final BufferedImage image = tile.image();
            for (int y = -1; y <= image.getHeight(); y++)
                for (int x = -1; x <= image.getWidth(); x++)
                    atlas.setRGB(
                            tile.x() + x,
                            tile.y() + y,
                            image.getRGB(
                                    Math.clamp(x, 0, image.getWidth() - 1),
                                    Math.clamp(y, 0, image.getHeight() - 1)));
        }
        final Map<String, Surface> owners = new LinkedHashMap<>();
        for (final var surface : surfaces)
            for (final String zone : zones(surface.source(), surface.side()))
                owners.put(zone, surface);
        final Map<String, JsonObject> bones = new LinkedHashMap<>(),
                bodySurfaces = new LinkedHashMap<>();
        for (final var surface : surfaces) {
            final boolean animated = surface.texture() != null && surface.texture().frames() > 1;
            final List<String> zones = zones(surface.source(), surface.side());
            final boolean replaced =
                    !zones.isEmpty()
                            && zones.stream().allMatch(zone -> owners.get(zone) != surface);
            if (!replaced && zones.stream().anyMatch(zone -> owners.get(zone) != surface))
                throw new IOException("A persona geometry source has partially replaced zones");
            final Tile tile = tiles.get(surface.texture() == null ? "body" : surface.tileId());
            for (final var element : surface.geometry().getAsJsonArray("bones")) {
                final JsonObject incoming = element.getAsJsonObject();
                if (!PersonaGeometry.includes(surface.geometry(), incoming, surface.side()))
                    continue;
                final JsonObject bone = PersonaGeometry.canonical(incoming);
                if (replaced || animated) {
                    bone.remove("cubes");
                    bone.remove("poly_mesh");
                } else if (bodyStrip != null && surface.texture() == null) {
                    PersonaGeometry.mapUvs(bone, bodySize, bodySize, 0, 0, bodySize);
                    PersonaGeometry.merge(bodySurfaces, bone.deepCopy());
                    bone.remove("cubes");
                    bone.remove("poly_mesh");
                } else
                    PersonaGeometry.mapUvs(
                            bone,
                            tile.image().getWidth(),
                            tile.image().getHeight(),
                            tile.x(),
                            tile.y(),
                            atlasSize);
                PersonaGeometry.merge(bones, bone);
            }
        }
        if (cape != null) {
            final Tile tile = tiles.get("cape");
            cape.bind(bones, capeModel, tile.x(), tile.y(), atlasSize);
        }
        final String identifier = "geometry.persona.body";
        final JsonObject model = new JsonObject(), description = new JsonObject();
        description.addProperty("identifier", identifier);
        description.addProperty("texture_width", atlasSize);
        description.addProperty("texture_height", atlasSize);
        model.add("description", description);
        final JsonArray boneArray = new JsonArray();
        bones.values().forEach(boneArray::add);
        model.add("bones", boneArray);
        final JsonObject document = new JsonObject();
        document.addProperty("format_version", "1.16.0");
        final JsonArray models = new JsonArray();
        models.add(model);
        document.add("minecraft:geometry", models);
        final JsonObject patch = new JsonObject(), bindings = new JsonObject();
        bindings.addProperty("default", identifier);
        patch.add("geometry", bindings);
        final List<PersonaModel.Animation> animations = new ArrayList<>();
        if (bodyStrip != null) {
            final Map<String, JsonObject> animated = new LinkedHashMap<>();
            for (final var entry : bones.entrySet()) {
                final JsonObject pose = entry.getValue().deepCopy();
                pose.remove("cubes");
                pose.remove("poly_mesh");
                animated.put(entry.getKey(), pose);
            }
            for (final var bone : bodySurfaces.values())
                PersonaGeometry.merge(animated, bone);
            final JsonObject animatedModel = new JsonObject(),
                    animatedDescription = new JsonObject();
            animatedDescription.addProperty("identifier", "geometry.persona.animated_body");
            animatedDescription.addProperty("texture_width", bodySize);
            animatedDescription.addProperty("texture_height", bodySize);
            animatedModel.add("description", animatedDescription);
            final JsonArray animatedBones = new JsonArray();
            animated.values().forEach(animatedBones::add);
            animatedModel.add("bones", animatedBones);
            models.add(animatedModel);
            bindings.addProperty("animated_128x128", "geometry.persona.animated_body");
            animations.add(new PersonaModel.Animation(bodyStrip, 3, bodyFrames, 0));
        }
        return new PersonaModel.Converted(
                atlas, document.toString(), patch.toString(), List.copyOf(animations));
    }

    private static List<String> zones(final JsonObject source, final int side) {
        if (!source.has("zone")) return List.of();
        final List<String> result = new ArrayList<>();
        final var value = source.get("zone");
        if (value.isJsonArray())
            value.getAsJsonArray().forEach(zone -> result.add(zone.getAsString()));
        else result.add(value.getAsString());
        return result.stream()
                .filter(
                        zone ->
                                (!zone.startsWith("left_") || (side & 1) != 0)
                                        && (!zone.startsWith("right_") || (side & 2) != 0))
                .toList();
    }

    private static BufferedImage compose(
            final List<Layer> layers,
            final int size,
            final BufferedImage clothingMap,
            final int frames) {
        final BufferedImage image =
                new BufferedImage(size, size * frames, BufferedImage.TYPE_INT_ARGB);
        for (final var layer : layers) {
            final var source = layer.texture();
            final int height = source.image().getHeight() / source.frames();
            for (int y = 0; y < image.getHeight(); y++) {
                final int offset = y / size % source.frames() * height;
                final int sy = (int) ((y % size + 0.5F) * height / size) + offset;
                for (int x = 0; x < size; x++) {
                    final int sx = (int) ((x + 0.5F) * source.image().getWidth() / size);
                    if (clothingMap != null && source.image().getRGB(sx, sy) >>> 24 != 0) {
                        final int map =
                                clothingMap.getRGB(
                                        x * clothingMap.getWidth() / size,
                                        y % size * clothingMap.getHeight() / size);
                        final int dx = Math.clamp(x + ((map >>> 16) & 255) - 128, 0, size - 1);
                        final int dy = Math.max(0, y + ((map >>> 8) & 255) - 128);
                        if (map >>> 24 != 0 && (dx != x || dy != y) && dy < image.getHeight()) {
                            final int tx = (int) ((dx + 0.5F) * source.image().getWidth() / size);
                            final int segment =
                                    y / (size * source.frames()) * (size * source.frames());
                            final int ty =
                                    Math.clamp(
                                            (dy - segment) * height / size,
                                            0,
                                            source.image().getHeight() - 1);
                            if (source.image().getRGB(tx, ty) >>> 24 == 0) image.setRGB(dx, dy, 0);
                        }
                    }
                    image.setRGB(
                            x,
                            y,
                            PersonaTint.blend(
                                    image.getRGB(x, y),
                                    source.image().getRGB(sx, sy),
                                    source.tintMap() == null ? 0 : source.tintMap().getRGB(sx, sy),
                                    layer.palette().authored(),
                                    layer.palette().selected()));
                }
            }
        }
        return image;
    }

    private static Map<String, Tile> pack(final Map<String, BufferedImage> images)
            throws IOException {
        for (int size = 256; size <= 2048; size *= 2) {
            final Map<String, Tile> tiles = new LinkedHashMap<>();
            int x = 0, y = 0, rowHeight = 0;
            for (final var entry : images.entrySet()) {
                final BufferedImage image = entry.getValue();
                final int width = image.getWidth() + 2, height = image.getHeight() + 2;
                if (width > size || height > size) break;
                if (x + width > size) {
                    x = 0;
                    y += rowHeight;
                    rowHeight = 0;
                }
                if (y + height > size) break;
                tiles.put(entry.getKey(), new Tile(image, x + 1, y + 1, size));
                x += width;
                rowHeight = Math.max(rowHeight, height);
            }
            if (tiles.size() == images.size()) return tiles;
        }
        throw new IOException("The equipped persona surfaces exceed the texture atlas");
    }

    private record Piece(
            PersonaPack pack,
            JsonObject metadata,
            List<JsonObject> recipes,
            int order) {
        boolean matchesSide(final JsonObject source) {
            for (final var recipe : recipes) {
                final int side = PersonaStyle.sideMask(recipe.get("id").getAsString());
                if (PersonaGeometry.includes(source, side)) return true;
            }
            return false;
        }
    }

    private record Layer(
            PersonaSources.Texture texture, PersonaTint.Palette palette) {}

    private record Surface(
            Piece piece,
            JsonObject source,
            JsonObject geometry,
            PersonaSources.Texture texture,
            JsonObject recipe,
            int side) {
        String tileId() {
            return piece.pack().id() + "/" + source.get("texture").getAsString() + "/" + recipe;
        }
    }

    private record Tile(BufferedImage image, int x, int y, int atlasSize) {}
}
