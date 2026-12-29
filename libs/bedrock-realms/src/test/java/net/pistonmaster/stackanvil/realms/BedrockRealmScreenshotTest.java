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

package net.pistonmaster.stackanvil.realms;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.net.URI;

final class BedrockRealmScreenshotTest {
    @Test
    void publishTargetsStayOnMediaHub() {
        assertEquals(
                "users/xuid(1)/screenshots/id/publish",
                BedrockRealmScreenshot.publishPath(
                        "https://mediahub.xboxlive.com/users/xuid(1)/screenshots/id/publish"));
        for (String url :
                new String[] {
                    "https://mediahub.xboxlive.com.other.example/publish",
                    "http://mediahub.xboxlive.com/publish",
                    "https://user@mediahub.xboxlive.com/publish"
                }) {
            assertThrows(
                    IllegalArgumentException.class, () -> BedrockRealmScreenshot.publishPath(url));
        }
    }

    @Test
    void uploadTargetsRequireSignedAzureHttpsUrls() {
        final URI uri =
                BedrockRealmScreenshot.blockUri(
                        "https://media.blob.core.windows.net/container/image?sig=value");
        assertEquals("sig=value&comp=block&blockId=QmxvY2tJZDAwMDAwMDE=", uri.getRawQuery());
        for (String url :
                new String[] {
                    "https://media.blob.core.windows.net/image",
                    "http://media.blob.core.windows.net/image?sig=value",
                    "https://blob.core.windows.net.other.example/image?sig=value"
                }) {
            assertThrows(
                    IllegalArgumentException.class, () -> BedrockRealmScreenshot.blockUri(url));
        }
    }
}
