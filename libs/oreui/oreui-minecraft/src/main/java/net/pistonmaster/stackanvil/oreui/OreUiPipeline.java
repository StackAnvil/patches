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
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** Dedicated GUI vertex payload: float tint and coverage, pixel atlas coordinates, and native text programs. */
public final class OreUiPipeline {
    private static final GuiPipeline[][] PIPELINES = {{create(false, false), create(false, true)},
            {create(true, false), create(true, true)}};
    private OreUiPipeline() { }

    public static GuiPipeline get(final boolean sdf, final boolean linearTint) {
        return PIPELINES[sdf ? 1 : 0][linearTint ? 1 : 0];
    }

    private static GuiPipeline create(final boolean sdf, final boolean linearTint) {
        return GuiPipeline.of(() -> build(sdf, linearTint));
    }

    private static RenderPipeline build(final boolean sdf, final boolean linearTint) {
        final var original = GuiPipeline.TEXTURED.pipeline();
        final var format = VertexFormat.builder(0)
                .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
                .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
                .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
                .addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
                .addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT).build();
        final var colors = original.getColorTargetStates().stream().map(color -> new ColorTargetState(
                Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), color.writeMask())).toArray(ColorTargetState[]::new);
        final var snippet = new RenderPipeline.Snippet(original.getShaders(), Optional.of(original.getShaderDefines()),
                Optional.of(original.getBindGroupLayouts()), colors, colors.length, Optional.ofNullable(original.getDepthStencilState()),
                Optional.of(original.getPolygonMode()), Optional.of(original.isCull()),
                original.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(original.getPrimitiveTopology()), original.pushConstantSize());
        final var builder = RenderPipeline.builder(snippet)
                .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/oreui_font/"
                        + (sdf ? "sdf" : "bitmap") + (linearTint ? "/linear" : "/encoded")))
                .withVertexShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_oreui_font"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_oreui_font"))
                .withVertexBinding(0, format);
        if (sdf) builder.withShaderDefine("OREUI_SDF");
        if (linearTint) builder.withShaderDefine("OREUI_LINEAR_TINT");
        return builder.build();
    }
}
