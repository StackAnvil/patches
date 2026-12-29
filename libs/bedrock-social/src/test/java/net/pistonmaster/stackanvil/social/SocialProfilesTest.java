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

package net.pistonmaster.stackanvil.social;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class SocialProfilesTest {
    @Test
    void partialPresencePreservesPicturesUntilExplicitRemoval() throws IOException {
        final var pictures = new HashMap<String, String>();
        final var account = new SocialAccount() {
            public String authorization() { throw new AssertionError("Unexpected network request"); }
            public void remember(String id, String picture) { pictures.put(id, picture); }
        };
        final var data = JsonParser.parseString("""
                {"people":[{"xuid":"42","displayPicRaw":"first"},{"xuid":"42","presenceState":"Online"},
                  {"xuid":"43","displayPicRaw":"old"},{"xuid":"43","displayPicRaw":""}]}
                """).getAsJsonObject();
        BedrockSocialService.parsePeople(account, data);
        assertEquals("first", pictures.get("42"));
        assertEquals("", pictures.get("43"));
    }

    @Test
    void presenceAndProfileCacheUseTheModernNameAndIgnoreMissingIds() throws IOException {
        final var names = new HashMap<String, String>();
        final var account = new SocialAccount() {
            public String authorization() { throw new AssertionError("Unexpected network request"); }
            public void rememberName(String id, String name) { names.put(id, name); }
        };
        final var data = JsonParser.parseString("""
                {"people":[{},{"xuid":"42","gamertag":"Old","uniqueModernGamertag":"New",
                 "presenceState":"Online","detail":{"friend":true}}]}
                """).getAsJsonObject();
        final var users = BedrockSocialService.parsePeople(account, data);
        assertEquals(1, users.size());
        assertTrue(users.getFirst().online());
        assertTrue(users.getFirst().friend());
        assertEquals("New", users.getFirst().name());
        assertEquals("New", names.get("42"));
    }
}
