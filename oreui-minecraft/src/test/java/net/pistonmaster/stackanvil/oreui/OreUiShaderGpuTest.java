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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.lwjgl.system.MemoryStack;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL33C.*;

@EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_FONT_GPU_TESTS", matches = "1")
class OreUiShaderGpuTest {
    // Original 1.26.60.5 GamefaceStandard fragment IR with supplied input/sample/math endpoints.
    // Selected shader arithmetic only: these controls do not establish native geometry or framebuffer parity.
    private record Control(boolean sdf, boolean linear, float sample, float ratio, float[] tint, float[] expected) { }
    private static final float[] WHITE = {1, 1, 1, 1};
    private static final float[] BLACK = {0, 0, 0, 1};
    private static final float[] TINT = {.15F, .3F, .45F, .6F};
    private static final Control[] CONTROLS = {
        new Control(false, false, .25F, 1, WHITE, new float[]{.5358867F, .5358867F, .5358867F, .5358867F}),
        new Control(false, false, .25F, 1, BLACK, new float[]{0, 0, 0, .13397168F}),
        new Control(false, false, 128F / 255, 1, TINT, new float[]{.066920266F, .13384053F, .20076078F, .26768106F}),
        new Control(false, true, 128F / 255, 1, TINT, new float[]{.081490815F, .16298163F, .24447243F, .32596326F}),
        new Control(true, false, 0, .125F, WHITE, new float[]{.011117792F, .011117792F, .011117792F, .011117792F}),
        new Control(true, false, 1, .125F, WHITE, new float[]{.99997956F, .99997956F, .99997956F, .99997956F}),
        new Control(true, false, 127F / 255, 1, WHITE, new float[]{.7164642F, .7164642F, .7164642F, .7164642F}),
        new Control(true, true, 128F / 255, .5F, TINT, new float[]{.08288493F, .16576986F, .24865477F, .33153972F}),
    };

    @Test
    void matchesOriginalRasterAndCpuDistanceCoverageWithFloatTint() {
        EglTestContext.run(() -> {
            final int vao = glGenVertexArrays(), source = glGenTextures(), target = glGenTextures(), framebuffer = glGenFramebuffers();
            final int[] programs = {program(false, false), program(false, true), program(true, false), program(true, true)};
            try (var stack = MemoryStack.stackPush()) {
                System.out.println("OreUI shader renderer: " + glGetString(GL_RENDERER));
                glBindVertexArray(vao);
                glBindTexture(GL_TEXTURE_2D, target);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 1, 1, 0, GL_RGBA, GL_FLOAT, 0L);
                glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
                glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, source);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_R32F, 1, 1, 0, GL_RED, GL_FLOAT, 0L);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glViewport(0, 0, 1, 1);
                glDisable(GL_BLEND); glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glDisable(GL_DITHER); glDisable(GL_FRAMEBUFFER_SRGB);
                final var identity = stack.floats(1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1);
                final var pixel = stack.mallocFloat(4);
                for (final var control : CONTROLS) {
                    final int program = programs[(control.sdf ? 2 : 0) + (control.linear ? 1 : 0)]; glUseProgram(program);
                    glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
                    glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false, identity);
                    glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false, identity);
                    glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 1, 1, GL_RED, GL_FLOAT, stack.floats(control.sample));
                    glVertexAttrib3f(0, 0, 0, 0); glVertexAttrib2f(1, control.tint[2], control.tint[3]);
                    glVertexAttribI2i(2, 0, 0); glVertexAttrib2f(3, control.tint[0], control.tint[1]); glVertexAttrib1f(4, control.ratio);
                    glDrawArrays(GL_POINTS, 0, 1); glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, pixel);
                    final float[] actual = new float[4]; pixel.get(0, actual);
                    assertArrayEquals(control.expected, actual, 2E-6F, control.toString());
                }
            } finally {
                glUseProgram(0); glBindFramebuffer(GL_FRAMEBUFFER, 0);
                for (final int program : programs) glDeleteProgram(program);
                glDeleteTextures(source); glDeleteTextures(target); glDeleteFramebuffers(framebuffer); glDeleteVertexArrays(vao);
            }
        });
    }

    private static int program(final boolean sdf, final boolean linear) {
        final int vertex = shader(GL_VERTEX_SHADER, resource("vsh", sdf, linear));
        final int fragment = shader(GL_FRAGMENT_SHADER, resource("fsh", sdf, linear));
        final int program = glCreateProgram();
        try {
            glAttachShader(program, vertex); glAttachShader(program, fragment); glLinkProgram(program);
            assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), glGetProgramInfoLog(program)); return program;
        } finally { glDeleteShader(vertex); glDeleteShader(fragment); }
    }
    private static int shader(final int kind, final String source) {
        final int shader = glCreateShader(kind); glShaderSource(shader, source); glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), glGetShaderInfoLog(shader)); return shader;
    }
    private static String resource(final String extension, final boolean sdf, final boolean linear) {
        try (var input = OreUiShaderGpuTest.class.getResourceAsStream("/assets/viafabricplus-bedrock/shaders/core/bedrock_oreui_font." + extension)) {
            assertNotNull(input);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("#version 330", "#version 330\n" + (sdf ? "#define OREUI_SDF\n" : "") + (linear ? "#define OREUI_LINEAR_TINT\n" : ""))
                    .replace("#include <minecraft:dynamictransforms.glsl>", "uniform mat4 ModelViewMat;")
                    .replace("#include <minecraft:projection.glsl>", "uniform mat4 ProjMat;");
        } catch (final IOException failure) { throw new IllegalStateException(failure); }
    }
}
