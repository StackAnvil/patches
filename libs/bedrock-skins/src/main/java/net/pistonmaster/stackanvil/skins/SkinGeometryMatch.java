/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
package net.pistonmaster.stackanvil.skins;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;

public final class SkinGeometryMatch {
    private SkinGeometryMatch() {}

    /**
     * Bedrock Dedicated Server 1.26.60.6 reorders object keys and prints every number with 16 significant
     * digits, so a returned 4D skin differs from the request in the last digit of values near 1e-7.
     * Compare structure exactly and numbers within a relative 1e-12, far below any visible model change.
     */
    public static boolean sameGeometry(final JsonElement expected, final JsonElement actual) {
        if (expected.isJsonObject() && actual.isJsonObject()) {
            final var left = expected.getAsJsonObject();
            final var right = actual.getAsJsonObject();
            if (!left.keySet().equals(right.keySet())) {
                return false;
            }
            for (final String key : left.keySet()) {
                if (!sameGeometry(left.get(key), right.get(key))) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonArray() && actual.isJsonArray()) {
            final var left = expected.getAsJsonArray();
            final var right = actual.getAsJsonArray();
            if (left.size() != right.size()) {
                return false;
            }
            for (int index = 0; index < left.size(); index++) {
                if (!sameGeometry(left.get(index), right.get(index))) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonPrimitive() && actual.isJsonPrimitive()
                && expected.getAsJsonPrimitive().isNumber() && actual.getAsJsonPrimitive().isNumber()) {
            final double left = expected.getAsDouble();
            final double right = actual.getAsDouble();
            return left == right || Math.abs(left - right) <= 1e-12 * Math.max(Math.abs(left), Math.abs(right));
        }
        return expected.equals(actual);
    }

    public static JsonElement geometry(final String data) {
        if (data.isEmpty()) {
            return new JsonPrimitive("");
        }
        try (JsonReader reader = new JsonReader(new StringReader(data))) {
            // A transport parsing bound, separate from native model dimensions and bone counts.
            reader.setNestingLimit(128);
            final JsonElement geometry = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Unexpected skin geometry fields");
            }
            return geometry;
        } catch (final IOException malformed) {
            throw new IllegalArgumentException("Invalid skin geometry", malformed);
        }
    }

}
