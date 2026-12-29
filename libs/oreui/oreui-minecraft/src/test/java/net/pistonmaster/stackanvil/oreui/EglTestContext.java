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

import org.lwjgl.egl.EGL;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL14.*;
import static org.lwjgl.egl.KHRCreateContext.*;
import static org.lwjgl.opengl.GL33C.*;

/** Owns one surfaceless GL context and releases it after the supplied driver checks. */
public final class EglTestContext {
    private EglTestContext() {}

    public static void run(final Runnable action) {
        final long display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        assertNotEquals(EGL_NO_DISPLAY, display);
        long surface = EGL_NO_SURFACE;
        long context = EGL_NO_CONTEXT;
        try (var stack = MemoryStack.stackPush()) {
            final var major = stack.mallocInt(1);
            final var minor = stack.mallocInt(1);
            assertTrue(eglInitialize(display, major, minor));
            EGL.createDisplayCapabilities(display, major.get(0), minor.get(0));
            assertTrue(eglBindAPI(EGL_OPENGL_API));
            final var configs = stack.mallocPointer(1);
            final var count = stack.mallocInt(1);
            assertTrue(eglChooseConfig(display, stack.ints(EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
                EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8,
                EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE), configs, count));
            assertTrue(count.get(0) > 0);
            surface = eglCreatePbufferSurface(display, configs.get(0), stack.ints(EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE));
            assertNotEquals(EGL_NO_SURFACE, surface);
            context = eglCreateContext(display, configs.get(0), EGL_NO_CONTEXT,
                stack.ints(EGL_CONTEXT_MAJOR_VERSION_KHR, 3, EGL_CONTEXT_MINOR_VERSION_KHR, 3,
                    EGL_CONTEXT_OPENGL_PROFILE_MASK_KHR, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT_KHR, EGL_NONE));
            assertNotEquals(EGL_NO_CONTEXT, context);
            assertTrue(eglMakeCurrent(display, surface, surface, context));
            GL.createCapabilities();
            action.run();
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            GL.setCapabilities(null);
            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
            if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
            eglTerminate(display);
        }
    }
}
