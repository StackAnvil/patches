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

package net.pistonmaster.stackanvil.oreui;

import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Uploads bundled OreUI theme images once and draws them as CSS border images. */
public final class OreUiImages implements AutoCloseable {
    private final OreUiAssets assets;
    private final Map<String, Texture> textures = new HashMap<>();
    private boolean closed;

    public OreUiImages(final OreUiAssets assets) { this.assets = assets; }

    /** A bundled theme image by its name without the content hash, such as {@code checkWhite}. */
    public Texture named(final String name) {
        final String prefix = "hbui/assets/" + name + "-";
        for (final String path : this.assets.images()) {
            if (path.startsWith(prefix) && path.substring(prefix.length()).matches("[0-9a-f]+\\.png")) return this.texture(path);
        }
        return null;
    }

    /** The uploaded image, or null when the bundle does not carry it. */
    public Texture texture(final String path) {
        if (this.closed || path == null) return null;
        final Texture cached = this.textures.get(path);
        if (cached != null) return cached;
        if (!this.assets.images().contains(path)) return null;
        try {
            final NativeImage pixels = NativeImage.read(this.assets.image(path));
            final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "oreui/" + UUID.randomUUID());
            Minecraft.getInstance().getTextureManager().registerProvider(id, new OreUiTexture(id::toString, pixels));
            final Texture texture = new Texture(id, pixels.getWidth(), pixels.getHeight());
            this.textures.put(path, texture);
            return texture;
        } catch (final IOException | RuntimeException failure) {
            return null;
        }
    }

    /**
     * Draws a border image with {@code fill}. {@code slice} is in texels (top, right, bottom, left) and {@code width} is
     * the drawn border in GUI pixels. Edges and the center stretch unless {@code repeat} is set.
     */
    public static void borderImage(final GuiGraphicsExtractor graphics, final Texture texture, final float x, final float y,
                                   final float width, final float height, final int[] slice, final float[] border,
                                   final boolean repeat, final int color) {
        if (texture == null || width <= 0 || height <= 0) return;
        final float top = Math.min(border[0], height / 2), right = Math.min(border[1], width / 2);
        final float bottom = Math.min(border[2], height / 2), left = Math.min(border[3], width / 2);
        final float[] xs = {x, x + left, x + width - right, x + width};
        final float[] ys = {y, y + top, y + height - bottom, y + height};
        final int[] us = {0, slice[3], texture.width - slice[1], texture.width};
        final int[] vs = {0, slice[0], texture.height - slice[2], texture.height};
        for (int row = 0; row < 3; row++) for (int column = 0; column < 3; column++) {
            final float x0 = xs[column], x1 = xs[column + 1], y0 = ys[row], y1 = ys[row + 1];
            final int u0 = us[column], u1 = us[column + 1], v0 = vs[row], v1 = vs[row + 1];
            if (x1 <= x0 || y1 <= y0 || u1 <= u0 || v1 <= v0) continue;
            // CSS repeat scales a middle tile by its adjacent border's scale, then tiles it from the region start.
            float tileWidth = x1 - x0, tileHeight = y1 - y0;
            if (repeat && column == 1) tileWidth = (u1 - u0) * (row == 1 ? ratio(border[0], slice[0]) : (y1 - y0) / (v1 - v0));
            if (repeat && row == 1) tileHeight = (v1 - v0) * (column == 1 ? ratio(border[3], slice[3]) : (x1 - x0) / (u1 - u0));
            tileWidth = Math.max(1, tileWidth);
            tileHeight = Math.max(1, tileHeight);
            for (float ty = y0; ty < y1; ty += tileHeight) for (float tx = x0; tx < x1; tx += tileWidth) {
                final float ex = Math.min(x1, tx + tileWidth), ey = Math.min(y1, ty + tileHeight);
                blit(graphics, texture, tx, ty, ex, ey, u0 / (float) texture.width, v0 / (float) texture.height,
                    (u0 + (u1 - u0) * (ex - tx) / tileWidth) / texture.width, (v0 + (v1 - v0) * (ey - ty) / tileHeight) / texture.height,
                    color);
            }
        }
    }

    private static float ratio(final float border, final int slice) { return slice > 0 && border > 0 ? border / slice : 1F; }

    /** Draws a whole image stretched over a box. */
    public static void image(final GuiGraphicsExtractor graphics, final Texture texture, final float x0, final float y0,
                             final float x1, final float y1, final int color) {
        if (texture == null) return;
        blit(graphics, texture, x0, y0, x1, y1, 0, 0, 1, 1, color);
    }

    private static void blit(final GuiGraphicsExtractor graphics, final Texture texture, final float x0, final float y0,
                             final float x1, final float y1, final float u0, final float v0, final float u1, final float v1,
                             final int color) {
        final int left = Math.round(x0), right = Math.round(x1), top = Math.round(y0), bottom = Math.round(y1);
        if (left >= right || top >= bottom) return;
        graphics.innerBlit(GuiPipeline.TEXTURED, texture.id, left, right, top, bottom, u0, u1, v0, v1, color);
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        for (final Texture texture : this.textures.values()) Minecraft.getInstance().getTextureManager().release(texture.id);
        this.textures.clear();
    }

    public record Texture(Identifier id, int width, int height) {}
}
