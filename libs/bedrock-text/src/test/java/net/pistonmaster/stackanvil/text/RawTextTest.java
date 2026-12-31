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
package net.pistonmaster.stackanvil.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class RawTextTest {
    @Test
    void substitutesNestedTranslationsWithoutReparsingArguments() {
        final String input = """
                {"rawtext":[{"translate":"greeting","with":{"rawtext":[{"text":"%s"},{"text":"World"}]}}]}
                """;
        assertEquals("World, %s!", RawText.resolve(input, key -> "%2, %1!"));
        assertEquals("{bad", RawText.resolve("{bad", key -> "ignored"));
        assertEquals("0023", LanguageIntegerFormat.format("%04d", 23));
    }

    @Test
    void characterLabelsPadOneByteAndPreserveNonAsciiValues() {
        assertEquals("  A", LanguageIntegerFormat.format("%3c", 0x141));
        assertEquals("\uDCFF  ", LanguageIntegerFormat.format("%-3c", -1));
    }

    @Test
    void preservesTextAroundKeyBindings() {
        final var runs = InputKeys.split("Press :_input_key.jump: now");
        assertEquals(new InputKeys.Part("key.jump", true), runs.get(1));
        assertEquals(" now", runs.getLast().text());
    }
}
