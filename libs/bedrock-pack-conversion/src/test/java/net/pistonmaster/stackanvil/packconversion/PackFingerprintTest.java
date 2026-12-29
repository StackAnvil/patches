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
package net.pistonmaster.stackanvil.packconversion;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PackFingerprintTest {
    @Test
    void ignoresFileEnumerationOrderButInvalidatesOnContentChange() {
        final var files = Map.of("a", new byte[]{1}, "b", new byte[]{2});
        final String key = key(new PackFingerprint.Source("test", "", List.of("a", "b"), files::get));
        assertEquals(key, key(new PackFingerprint.Source("test", "", List.of("b", "a"), files::get)));
        files.get("b")[0]++;
        assertNotEquals(key, key(new PackFingerprint.Source("test", "", List.of("a", "b"), files::get)));
    }

    private static String key(PackFingerprint.Source source) {
        return PackFingerprint.fingerprint("test", 1, 2, "1", List.of(source));
    }
}
