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
package net.pistonmaster.stackanvil.jsonui;

import java.util.Map;
import java.util.LinkedHashMap;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;
import java.util.function.Function;

public final class UiDocuments {

    private UiDocuments() {
    }

    public static Map<String, byte[]> documents(Map<String, byte[]> files, int maxBytes, Predicate<String> safePath, Function<byte[], String> normalize) {
        final Map<String, byte[]> documents = new LinkedHashMap<>();
        files.forEach((path, bytes) -> {
            if (!safePath.test(path) || !path.endsWith(".json") || bytes.length > maxBytes) {
                return;
            }
            try {
                String document = normalize.apply(bytes);
                if (document != null) documents.put(path, document.getBytes(StandardCharsets.UTF_8));
            } catch (final RuntimeException malformed) {
                // An unrelated malformed declaration does not disable other UI files.
            }
        });
        return documents;
    }
}
