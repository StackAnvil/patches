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

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.file.Path;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureProvider.IntermediaryResources;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Keeps the CPU copy for glyph uploads and texture reloads. */
final class OreUiTexture implements TextureProvider<IntermediaryResources, OreUiTexture>, TextureHandle, AutoCloseable {
    private final NativeImage pixels;
    private final TextureResources resources;
    private int references;
    private boolean closed;

    public OreUiTexture(final Supplier<String> name, final NativeImage pixels) {
        this.pixels = pixels;
        this.resources = TextureResources.from2dImage(name, pixels);
    }


    public NativeImage getPixels() { return this.pixels; }
    public GpuTexture getTexture() { return this.resources.texture(); }

    @Override public GpuTextureView textureView() { return this.resources.textureView(); }
    @Override public GpuSampler sampler() { return this.resources.sampler(); }
    @Override public IntermediaryResources prepareState(final ResourceManager manager, final Identifier id) { return this.prepare(); }
    @Override public IntermediaryResources missingState() { return this.prepare(); }

    // TextureManager releases the old handle before creating its replacement. The prepared state
    // keeps the same pixels and GPU view alive across that gap, even if the reload is cancelled.
    private IntermediaryResources prepare() {
        this.retain();
        return this::release;
    }

    private synchronized void retain() {
        if (this.closed) throw new IllegalStateException("Bedrock texture is closed");
        this.references++;
    }

    private synchronized void release() {
        if (--this.references == 0) this.close();
    }

    @Override
    public OreUiTexture createTexture(final IntermediaryResources state, final Identifier id) {
        this.retain();
        return this;
    }

    @Override
    public void dumpContents(final Identifier id, final Path path, final OreUiTexture texture) {
        this.resources.dumpContents(id, path);
    }

    @Override
    public void releaseTexture(final OreUiTexture texture) {
        texture.release();
    }

    @Override
    public synchronized void close() {
        if (this.closed) return;
        this.closed = true;
        this.resources.close();
        this.pixels.close();
    }
}
