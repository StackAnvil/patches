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

package net.pistonmaster.stackanvil.marketplace;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

class MarketplaceCatalogTest {
    @Test
    void onlyOwnedSkinPacksSurviveNestedStorePages() throws IOException {
        final var page = JsonParser.parseString("""
                {"result":{"rows":[{"ownership":"Purchased","title":"Owned",
                  "id":"40000000-0000-0000-0000-000000000001",
                  "packIdentity":[{"type":"skinpack","uuid":"40000000-0000-0000-0000-000000000002"}]},
                  {"ownership":"Available","packIdentity":[{"type":"skinpack"}]}]}}
                """).getAsJsonObject();
        final var items = OwnedSkinPacks.parse(page);
        assertEquals(1, items.size());
        assertEquals("Owned", items.getFirst().name());
    }

    @Test
    void downloadValidationRejectsHostSuffixesAndEmbeddedCredentials() {
        assertDoesNotThrow(() -> MarketplaceCatalog.validateDownload(URI.create("https://xforgeassets1.xboxlive.com/file")));
        for (String url : new String[]{"https://xforgeassets1.xboxlive.com.example.org/file",
                "https://user@xforgeassets1.xboxlive.com/file"}) {
            assertThrows(IOException.class, () -> MarketplaceCatalog.validateDownload(URI.create(url)));
        }
    }
}
