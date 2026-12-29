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

package net.pistonmaster.stackanvil.emotes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Pack-local emote translations and the target client's announcement repeat rules. */
public final class BedrockEmoteMessages {
    private final Map<String, Map<String, String>> languages;

    private BedrockEmoteMessages(final Map<String, Map<String, String>> languages) {
        this.languages = Map.copyOf(languages);
    }

    public static BedrockEmoteMessages read(final Map<String, byte[]> files) throws IOException {
        final Map<String, Map<String, String>> languages = new HashMap<>();
        for (final var file : files.entrySet()) {
            String path = file.getKey();
            if (path.startsWith("texts/")) path = path.substring(6);
            if (path.contains("/") || !path.endsWith(".lang")) continue;
            final String language = path.substring(0, path.length() - 5).toLowerCase(Locale.ROOT);
            if (!language.matches("[a-z]{2,3}_[a-z]{2}")) continue;
            if (file.getValue().length > 64 * 1024)
                throw new IOException("The emote translation file is too large");
            final Map<String, String> messages = new HashMap<>();
            for (String line : new String(file.getValue(), StandardCharsets.UTF_8).split("\\R")) {
                if (line.startsWith("\uFEFF")) line = line.substring(1);
                final int comment = line.indexOf("##");
                if (comment >= 0) line = line.substring(0, comment);
                final int equals = line.indexOf('=');
                if (equals < 0) continue;
                final String key = line.substring(0, equals).strip();
                if (!key.equals("persona.offer.title")
                        && !key.equals("persona.emote.chat_message")
                        && !key.equals("persona.emote.easter_egg")) continue;
                final String value = line.substring(equals + 1).strip();
                if (value.length() > 4096)
                    throw new IOException("The emote translation is too long");
                messages.put(key, value);
            }
            final var previous = languages.putIfAbsent(language, Map.copyOf(messages));
            if (previous != null && !previous.equals(messages))
                throw new IOException("The emote has ambiguous translations");
        }
        return new BedrockEmoteMessages(languages);
    }

    public String message(final String language, final boolean alternate, final String player) {
        final String key = alternate ? "persona.emote.easter_egg" : "persona.emote.chat_message";
        return format(translation(language, key), player);
    }

    public String title(final String language) {
        return translation(language, "persona.offer.title");
    }

    private String translation(final String language, final String key) {
        return languages.getOrDefault(language.toLowerCase(Locale.ROOT), Map.of()).getOrDefault(
                key, languages.getOrDefault("en_us", Map.of()).getOrDefault(key, ""));
    }

    public static String format(final String template, final String player) {
        final StringBuilder result = new StringBuilder();
        boolean highlighted = false;
        int cursor = 0;
        while (cursor < template.length()) {
            final int escape = next(template, '\\', cursor);
            final int actor = next(template, '@', cursor);
            final int highlight = next(template, '&', cursor);
            if (escape < actor
                    && escape < highlight
                    && (actor - escape == 1 || highlight - escape == 1)) {
                result.append(template, cursor, escape).append(template.charAt(escape + 1));
                cursor = escape + 2;
            } else if (actor < highlight) {
                result.append(template, cursor, actor).append("§b").append(player).append("§r");
                cursor = actor + 1;
            } else if (highlight != Integer.MAX_VALUE) {
                result.append(template, cursor, highlight).append(highlighted ? "§r" : "§a");
                highlighted = !highlighted;
                cursor = highlight + 1;
            } else {
                result.append(template, cursor, template.length());
                if (highlighted) result.append("§r");
                break;
            }
        }
        return result.toString();
    }

    private static int next(final String value, final char marker, final int cursor) {
        final int index = value.indexOf(marker, cursor);
        return index < 0 ? Integer.MAX_VALUE : index;
    }

    public static final class Repeat {
        private UUID previous;
        private long deadline;
        private int count;

        /**
         * Returns null during the cooldown; true selects the fifth announcement's alternate text.
         */
        public Boolean select(final UUID emote, final long nowMillis) {
            if (!emote.equals(previous) || nowMillis > deadline) {
                count = 0;
                previous = emote;
            }
            // The native gate compares float milliseconds and extends rejected attempts' deadline.
            final boolean allowed = (float) (deadline - 28_500) <= (float) nowMillis;
            deadline = nowMillis + 30_000;
            if (!allowed) return null;
            if (++count < 5) return false;
            count = 0;
            previous = null;
            deadline = 0;
            return true;
        }
    }
}
