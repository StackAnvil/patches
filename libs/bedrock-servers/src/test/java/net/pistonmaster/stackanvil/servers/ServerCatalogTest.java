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
package net.pistonmaster.stackanvil.servers;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import com.google.gson.JsonParser;

import static org.junit.jupiter.api.Assertions.*;

final class ServerCatalogTest {
    @Test
    void validatesJoinPortAndRejectsImpossibleOccupancy() throws Exception {
        var response = JsonParser.parseString("""
                {"result":{"networkProtocol":"http","ipV4Address":"example.org","port":19132}}
                """).getAsJsonObject();
        assertEquals("nethernet://example.org:19132", ServerCatalog.parseJoin(response, "rpc", "http", "default").address());
        response.getAsJsonObject("result").addProperty("port", 65536);
        assertThrows(IOException.class, () -> ServerCatalog.parseJoin(response, "rpc", "http", "default"));
        assertThrows(IOException.class, () -> ServerStatus.parse("""
                {"players":17,"maxPlayers":16,"name":"world","version":"1"}
                """, 10));
    }
}
