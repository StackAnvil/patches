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

package net.pistonmaster.stackanvil.servers;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;

public final class ServerStatus {

    private ServerStatus() {
    }

    public static Status parse(final String body, final long latency) throws IOException {
        try {
            final JsonObject info = JsonParser.parseString(body).getAsJsonObject();
            final int players = info.getAsJsonPrimitive("players").getAsBigDecimal().intValueExact();
            final int maxPlayers = info.getAsJsonPrimitive("maxPlayers").getAsBigDecimal().intValueExact();
            if (players < 0 || maxPlayers < 0 || players > maxPlayers) {
                throw new IllegalArgumentException("Invalid player counts");
            }
            return new Status(players, maxPlayers, latency, info.get("name").getAsString(), info.get("version").getAsString());
        } catch (RuntimeException exception) {
            throw new IOException("Bedrock server sent invalid HTTP status metadata", exception);
        }
    }

    public record Status(int players, int maxPlayers, long latencyMillis, String motd, String version) {
    }
}
