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
package net.pistonmaster.stackanvil.fonts;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;
import java.util.BitSet;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Bounded Unicode cmap coverage, shared with clients without transporting font files. */
public final class UiFontGlyphs {

    private static final int MAX_BYTES = (Character.MAX_CODE_POINT + 1) / 8;
    private static final UiFontGlyphs EMPTY = new UiFontGlyphs(new BitSet());
    private final BitSet characters;
    private String encoded;

    private UiFontGlyphs(final BitSet characters) {
        this.characters = characters;
    }

    public boolean supports(final String text) {
        int offset = 0;
        while (offset < text.length()) {
            final int character = text.codePointAt(offset);
            offset += Character.charCount(character);
            if (character == '§' && offset < text.length()) {
                offset += Character.charCount(text.codePointAt(offset));
            } else if (!this.characters.get(character)) {
                return false;
            }
        }
        return true;
    }

    public String encode() {
        if (this.encoded == null) {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DeflaterOutputStream compressed = new DeflaterOutputStream(bytes)) {
                compressed.write(this.characters.toByteArray());
            } catch (final IOException exception) {
                throw new IllegalStateException("Cannot encode UI font coverage", exception);
            }
            this.encoded = Base64.getEncoder().encodeToString(bytes.toByteArray());
        }
        return this.encoded;
    }

    public static UiFontGlyphs decode(final String encoded) {
        if (encoded.length() > (MAX_BYTES + 1024) * 4 / 3) {
            throw new IllegalArgumentException("UI font coverage exceeds Unicode bounds");
        }
        try (InflaterInputStream stream = new InflaterInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))) {
            final byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IllegalArgumentException("UI font coverage exceeds Unicode bounds");
            }
            final UiFontGlyphs result = new UiFontGlyphs(BitSet.valueOf(bytes));
            result.encoded = encoded;
            return result;
        } catch (final IOException exception) {
            throw new IllegalArgumentException("Invalid UI font coverage", exception);
        }
    }

    public static UiFontGlyphs read(final byte[] font) {
        if (font == null || font.length < 12) {
            return EMPTY;
        }
        try {
            final ByteBuffer bytes = ByteBuffer.wrap(font).order(ByteOrder.BIG_ENDIAN);
            final int count = unsigned(bytes, 4);
            if (bytes.getInt(0) != 0x00010000 || count > 256 || 12L + count * 16L > bytes.limit()) {
                return EMPTY;
            }
            for (int i = 0; i < count; i++) {
                final int record = 12 + i * 16;
                if (bytes.getInt(record) != 0x636D6170) {
                    continue;
                }
                final long offset = Integer.toUnsignedLong(bytes.getInt(record + 8));
                final long length = Integer.toUnsignedLong(bytes.getInt(record + 12));
                if (offset + length > bytes.limit() || length < 4) {
                    return EMPTY;
                }
                return readCmap(bytes.slice((int) offset, (int) length).order(ByteOrder.BIG_ENDIAN));
            }
        } catch (final IndexOutOfBoundsException | IllegalArgumentException ignored) {
            // An unusable optional cmap selects the ordinary bitmap fallback.
        }
        return EMPTY;
    }

    private static UiFontGlyphs readCmap(final ByteBuffer bytes) {
        final int count = unsigned(bytes, 2);
        if (unsigned(bytes, 0) != 0 || 4L + count * 8L > bytes.limit()) {
            return EMPTY;
        }
        ByteBuffer selected = null;
        int priority = -1;
        for (int i = 0; i < count; i++) {
            final int record = 4 + i * 8;
            final int platform = unsigned(bytes, record);
            final int encoding = unsigned(bytes, record + 2);
            if (platform != 0 && !(platform == 3 && (encoding == 1 || encoding == 10)) || platform == 0 && encoding == 5) {
                continue;
            }
            final long offset = Integer.toUnsignedLong(bytes.getInt(record + 4));
            if (offset + 4 > bytes.limit()) {
                return EMPTY;
            }
            final int format = unsigned(bytes, (int) offset);
            final int rank = switch (format) {
                case 12, 13 -> 2;
                case 0, 4, 6 -> 1;
                default -> -1;
            };
            if (rank < 0 || rank < priority) {
                continue;
            }
            final long length = format >= 12 ? Integer.toUnsignedLong(bytes.getInt((int) offset + 4)) : unsigned(bytes, (int) offset + 2);
            if (length < 6 || offset + length > bytes.limit()) {
                return EMPTY;
            }
            selected = bytes.slice((int) offset, (int) length).order(ByteOrder.BIG_ENDIAN);
            priority = rank;
        }
        if (selected == null) {
            return EMPTY;
        }
        final BitSet result = new BitSet();
        switch (unsigned(selected, 0)) {
            case 0 -> {
                if (selected.limit() < 262) {
                    return EMPTY;
                }
                for (int c = 0; c < 256; c++) {
                    if (selected.get(6 + c) != 0) {
                        result.set(c);
                    }
                }
            }
            case 4 -> {
                final int segments = unsigned(selected, 6) / 2;
                if (segments == 0 || unsigned(selected, 6) % 2 != 0 || 16L + segments * 8L > selected.limit()) {
                    return EMPTY;
                }
                int previous = -1;
                for (int i = 0; i < segments; i++) {
                    final int end = unsigned(selected, 14 + i * 2);
                    final int start = unsigned(selected, 16 + segments * 2 + i * 2);
                    final int delta = unsigned(selected, 16 + segments * 4 + i * 2);
                    final int word = 16 + segments * 6 + i * 2;
                    final int offset = unsigned(selected, word);
                    if (start > end || start <= previous) {
                        return EMPTY;
                    }
                    for (int c = start; c <= end; c++) {
                        int glyph;
                        if (offset == 0) {
                            glyph = (c + delta) & 0xFFFF;
                        } else {
                            final int address = word + offset + 2 * (c - start);
                            if (address < 16 + segments * 8 || address + 2 > selected.limit()) {
                                return EMPTY;
                            }
                            glyph = unsigned(selected, address);
                            if (glyph != 0) {
                                glyph = (glyph + delta) & 0xFFFF;
                            }
                        }
                        if (glyph != 0) {
                            result.set(c);
                        }
                    }
                    previous = end;
                }
                if (previous != 0xFFFF) {
                    return EMPTY;
                }
            }
            case 6 -> {
                final int start = unsigned(selected, 6);
                final int entries = unsigned(selected, 8);
                if (start + entries > 65536 || 10L + entries * 2L > selected.limit()) {
                    return EMPTY;
                }
                for (int i = 0; i < entries; i++) {
                    if (unsigned(selected, 10 + i * 2) != 0) {
                        result.set(start + i);
                    }
                }
            }
            case 12, 13 -> {
                final boolean constant = unsigned(selected, 0) == 13;
                final long groups = Integer.toUnsignedLong(selected.getInt(12));
                if (16 + groups * 12 > selected.limit()) {
                    return EMPTY;
                }
                long previous = -1;
                for (int i = 0; i < groups; i++) {
                    final int record = 16 + i * 12;
                    final long start = Integer.toUnsignedLong(selected.getInt(record));
                    final long end = Integer.toUnsignedLong(selected.getInt(record + 4));
                    final long glyph = Integer.toUnsignedLong(selected.getInt(record + 8));
                    if (start <= previous || start > end || end > Character.MAX_CODE_POINT || glyph > 65535 || !constant && glyph + end - start > 65535) {
                        return EMPTY;
                    }
                    final int first = (int) start + (!constant && glyph == 0 ? 1 : 0);
                    if ((!constant || glyph != 0) && first <= end) {
                        result.set(first, (int) end + 1);
                    }
                    previous = end;
                }
            }
            default -> {
                return EMPTY;
            }
        }
        return new UiFontGlyphs(result);
    }

    private static int unsigned(final ByteBuffer bytes, final int offset) {
        return Short.toUnsignedInt(bytes.getShort(offset));
    }

}
