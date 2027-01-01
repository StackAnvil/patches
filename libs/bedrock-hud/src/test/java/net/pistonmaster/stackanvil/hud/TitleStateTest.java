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

package net.pistonmaster.stackanvil.hud;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TitleStateTest {

    @Test
    void clearDiscardsTheSubtitleWaitingForTheNextTitleAfterExpiry() {
        var clock = new AtomicLong();
        var state = new TitleState(clock::get);
        state.update(TitleState.Event.TIMES, "", 0, 30, 0);
        state.update(TitleState.Event.TITLE, "first", 0, 0, 0);
        clock.set(3_000_000_000L);
        state.update(TitleState.Event.SUBTITLE, "discard", 0, 0, 0);
        state.update(TitleState.Event.CLEAR, "", 0, 0, 0);
        state.update(TitleState.Event.TITLE, "second", 0, 0, 0);
        assertEquals("", state.subtitle());
    }

    @Test
    void aClearPreservesTheCurrentSubtitlePeriodButExpiryStagesTheNextSubtitle() {
        var clock = new AtomicLong();
        var state = new TitleState(clock::get);
        state.update(TitleState.Event.TIMES, "", 0, 1, 0);
        state.update(TitleState.Event.TITLE, "first", 0, 0, 0);
        state.update(TitleState.Event.CLEAR, "", 0, 0, 0);
        state.update(TitleState.Event.SUBTITLE, "current", 0, 0, 0);
        assertEquals("current", state.subtitle());
        clock.set(50_000_000L);
        state.update(TitleState.Event.SUBTITLE, "next", 0, 0, 0);
        assertEquals("current", state.subtitle());
        state.update(TitleState.Event.TITLE, "second", 0, 0, 0);
        assertEquals("next", state.subtitle());
    }

    @Test
    void aMissingActionBarClearsOnlyAnExistingPresentation() {
        var state = new ActionBarState();
        assertEquals(ActionBarState.Change.SHOW, state.update("first", () -> true));
        assertEquals(ActionBarState.Change.NONE, state.update("", () -> false));
        assertEquals(ActionBarState.Change.CLEAR, state.update("second", () -> false));
        assertEquals(ActionBarState.Change.NONE, state.update("third", () -> false));
    }
}
