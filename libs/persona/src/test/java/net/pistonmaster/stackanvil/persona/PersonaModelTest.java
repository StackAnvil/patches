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

import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class PersonaModelTest {

    @Test
    void packsTextureAndTranslatesMeshIntoBedrockCoordinates() throws Exception {
        final byte[] glb = model();
        final var converted = PersonaModel.convert(glb);
        final var geometry = JsonParser.parseString(converted.geometry()).getAsJsonObject();
        final var body = geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
            .getAsJsonArray("bones").get(1).getAsJsonObject();
        final var mesh = body.getAsJsonObject("poly_mesh");

        assertEquals(128, converted.atlas().getWidth());
        assertEquals(0xFF2474A8, converted.atlas().getRGB(0, 0));
        assertEquals(24F, body.getAsJsonArray("pivot").get(1).getAsFloat());
        assertEquals(-5F, body.getAsJsonArray("pivot").get(2).getAsFloat());
        assertEquals(-6F, mesh.getAsJsonArray("positions").get(0).getAsJsonArray().get(2).getAsFloat());
        assertEquals(-1F, mesh.getAsJsonArray("normals").get(0).getAsJsonArray().get(2).getAsFloat());
        assertEquals(25F, mesh.getAsJsonArray("positions").get(1).getAsJsonArray().get(1).getAsFloat());
        assertEquals(1F, mesh.getAsJsonArray("positions").get(2).getAsJsonArray().get(0).getAsFloat());
        assertEquals(24F, mesh.getAsJsonArray("positions").get(0).getAsJsonArray().get(1).getAsFloat());
        assertEquals(1F, mesh.getAsJsonArray("uvs").get(0).getAsJsonArray().get(1).getAsFloat());
        assertEquals("tri_list", mesh.get("polys").getAsString());
    }

    @Test
    void rejectsTruncatedModel() throws Exception {
        final byte[] glb = model();
        assertThrows(IOException.class, () -> PersonaModel.convert(Arrays.copyOf(glb, glb.length - 1)));
    }

    private static byte[] model() throws IOException {
        final BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF2474A8);
        final ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        final int imageOffset = 3 * (3 + 3 + 2) * Float.BYTES;
        final byte[] texture = png.toByteArray();
        final String json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":%d}],
             "bufferViews":[
               {"buffer":0,"byteOffset":0,"byteLength":36},
               {"buffer":0,"byteOffset":36,"byteLength":36},
               {"buffer":0,"byteOffset":72,"byteLength":24},
               {"buffer":0,"byteOffset":%d,"byteLength":%d}],
             "accessors":[
               {"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
               {"bufferView":1,"componentType":5126,"count":3,"type":"VEC3"},
               {"bufferView":2,"componentType":5126,"count":3,"type":"VEC2"}],
             "images":[{"bufferView":3,"mimeType":"image/png"}],
             "textures":[{"source":0}],
             "materials":[{"pbrMetallicRoughness":{"baseColorTexture":{"index":0}}}],
             "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"TEXCOORD_0":2},"material":0}]}],
             "nodes":[{"name":"root","translation":[0,0,2],"children":[1]},{"name":"body","translation":[0,24,3],"mesh":0}],
             "scenes":[{"nodes":[0]}]}
            """.formatted(imageOffset + texture.length, imageOffset, texture.length);
        final byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        final int jsonLength = (jsonBytes.length + 3) & ~3;
        final int binaryLength = (imageOffset + texture.length + 3) & ~3;
        final ByteBuffer glb = ByteBuffer.allocate(12 + 8 + jsonLength + 8 + binaryLength).order(ByteOrder.LITTLE_ENDIAN);
        glb.putInt(0x46546C67).putInt(2).putInt(glb.capacity());
        glb.putInt(jsonLength).putInt(0x4E4F534A).put(jsonBytes);
        while (glb.position() < 20 + jsonLength) {
            glb.put((byte) ' ');
        }
        glb.putInt(binaryLength).putInt(0x004E4942);
        for (final float value : new float[] {
            0, 0, 1, 1, 0, 1, 0, 1, 1,
            0, 0, 1, 0, 0, 1, 0, 0, 1,
            0, 0, 1, 0, 1, 1
        }) {
            glb.putFloat(value);
        }
        glb.put(texture);
        return glb.array();
    }
}
