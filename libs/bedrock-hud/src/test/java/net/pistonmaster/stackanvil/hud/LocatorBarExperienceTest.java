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
import static org.junit.jupiter.api.Assertions.*;

class LocatorBarExperienceTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void firstObservedExperienceAndLevelOnlyChangesHideTheLocatorForFiveSeconds() {
        final var experience = new LocatorBarExperience();
        assertTrue(experience.showsLocator(0, false, 0, 0F));
        assertFalse(experience.showsLocator(SECOND, false, 3, 0.5F));
        assertFalse(experience.showsLocator(6 * SECOND, false, 3, 0.5F));
        assertTrue(experience.showsLocator(6 * SECOND + 1, false, 3, 0.5F));
        assertFalse(experience.showsLocator(7 * SECOND, false, 4, 0.5F));
        assertTrue(experience.showsLocator(13 * SECOND, false, 4, 0.5F + Math.ulp(1F)));
    }

    @Test
    void creativeShowsTheLocatorAndDefersExperienceChangesUntilTheModeChanges() {
        final var experience = new LocatorBarExperience();
        assertTrue(experience.showsLocator(SECOND, true, 7, 0.25F));
        assertTrue(experience.showsLocator(20 * SECOND, true, 7, 0.25F));
        assertFalse(experience.showsLocator(20 * SECOND, false, 7, 0.25F));
        assertTrue(experience.showsLocator(26 * SECOND, false, 7, 0.25F));
    }
}
