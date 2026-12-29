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
package net.pistonmaster.stackanvil.commands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class CommandArgumentsTest {
    @Test
    void keepsQuotedBracketsAndRejectsUnclosedSelectors() {
        final String selector = "@e[name=\"a ] b\"]";
        assertEquals(selector.length(), CommandArguments.targetEnd(selector + " next", 0));
        assertThrows(CommandArguments.InvalidTarget.class, () -> CommandArguments.targetEnd("@e[", 0));
        assertTrue(CommandArguments.range("!..2").contains(3));
        assertFalse(CommandArguments.range("!..2").contains(-1));
        assertTrue(CommandArguments.shouldSuggest("sword", "iron_sword"));
    }
}
