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

import com.google.gson.JsonObject;

/** The destination advertised by a native party's PlayFab lobby. */
public record BedrockPartyDestination(
        Type type, String id, int port, String name, String cookie, Intent intent) {
    public enum Type {
        Realm,
        External,
        P2P,
        Gathering
    }

    public enum Intent {
        Notify,
        OptIn,
        OptOut
    }

    public BedrockPartyDestination {
        if (id.isBlank() || id.length() > 2048 || port < 0 || port > 65535)
            throw new IllegalArgumentException("Invalid party destination");
        if (type == Type.Realm && (!id.matches("[0-9]{1,19}") || Long.parseLong(id) <= 0))
            throw new IllegalArgumentException("Invalid Realm destination");
        if (type == Type.External && port == 0)
            throw new IllegalArgumentException("Missing server port");
    }

    public boolean sameTarget(final BedrockPartyDestination other) {
        return other != null
                && this.type == other.type
                && this.id.equals(other.id)
                && this.port == other.port
                && this.cookie.equals(other.cookie);
    }

    public static BedrockPartyDestination parse(final JsonObject lobby) {
        try {
            final Type type = Type.valueOf(text(lobby, "DestinationType"));
            final String intent = text(lobby, "Intent");
            final String port = text(lobby, "DestinationPort");
            return new BedrockPartyDestination(
                    type,
                    text(lobby, "DestinationId"),
                    port.isBlank() ? 0 : Integer.parseInt(port),
                    text(lobby, "DestinationScanText"),
                    text(lobby, "Cookie"),
                    intent.isBlank() ? Intent.Notify : Intent.valueOf(intent));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String text(final JsonObject data, final String key) {
        return data.has(key) && data.get(key).isJsonPrimitive() ? data.get(key).getAsString() : "";
    }
}
