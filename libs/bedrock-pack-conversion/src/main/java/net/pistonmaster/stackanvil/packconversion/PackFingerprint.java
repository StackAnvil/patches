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
package net.pistonmaster.stackanvil.packconversion;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.function.Function;

/** Pack order affects resource selection. File enumeration order does not. */
public final class PackFingerprint {
    private PackFingerprint() {}

    public record Source(String key, String selectedSubpack, Collection<String> files, Function<String, byte[]> read) {}

    public static String fingerprint(String implementation, int zipFormat, int resourceFormat,
                                     String conversionVersion, Collection<Source> packs) {
        final MessageDigest digest = digest("SHA-256");
        try (var output = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), digest))) {
            writeString(output, implementation);
            output.writeInt(zipFormat);
            output.writeInt(resourceFormat);
            writeString(output, conversionVersion);
            for (Source pack : packs) {
                writeString(output, pack.key());
                writeString(output, pack.selectedSubpack());
                final List<String> paths = new ArrayList<>(pack.files());
                paths.sort(String::compareTo);
                output.writeInt(paths.size());
                for (String path : paths) {
                    writeString(output, path);
                    final byte[] bytes = pack.read().apply(path);
                    output.writeInt(bytes.length);
                    output.write(bytes);
                }
            }
        } catch (final IOException e) {
            throw new CompletionException(e);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void writeString(final DataOutputStream output, final String value) throws IOException {
        final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static MessageDigest digest(final String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithm + " is not available", e);
        }
    }
}
