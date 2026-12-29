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

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class PersonaSourcesTest {
    @Test
    void skipsUnequippedTexturesBeforeDecodingAndChecksTheSelectedMask() throws IOException {
        final var pack = new Piece("arms", Map.of(
                "piece.meta.json", """
                        {"texture_sources":[
                          {"side":"right","texture":"unavailable.png"},
                          {"side":"left","texture":"arm.png","tint_map":"arm.tga","animated":true,"frames":2}
                        ]}
                        """.getBytes(StandardCharsets.UTF_8)));
        final int side = PersonaStyle.sideMask("arms/fl");
        final var textures = PersonaSources.read(pack, source -> PersonaGeometry.includes(source, side));
        assertEquals(1, textures.size());
        assertSame(pack.image("arm.png"), textures.getFirst().image());
        assertSame(pack.mask("arm.tga"), textures.getFirst().tintMap());
        assertEquals(2, textures.getFirst().frames());
        assertThrows(IOException.class, () -> PersonaSources.read(pack));
    }

    private record Piece(String id, Map<String, byte[]> files) implements PersonaPack {
        private static final BufferedImage ARM = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);
        private static final BufferedImage MASK = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);

        @Override
        public int order(final String type) throws IOException {
            throw new IOException("Unexpected layer " + type);
        }

        @Override
        public BufferedImage image(final String path) throws IOException {
            if (!"arm.png".equals(path)) throw new IOException("Missing image " + path);
            return ARM;
        }

        @Override
        public BufferedImage mask(final String path) throws IOException {
            if (!"arm.tga".equals(path)) throw new IOException("Missing mask " + path);
            return MASK;
        }
    }
}
