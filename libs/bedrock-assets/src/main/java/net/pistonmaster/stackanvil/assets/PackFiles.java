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
package net.pistonmaster.stackanvil.assets;

import java.io.IOException;
import java.nio.file.*;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class PackFiles {
    private PackFiles() {}

    public static void evictLeastRecentlyUsed(final Collection<Path> files, final long maxBytes, final Set<Path> retained, final long keepModifiedSince) {
        final List<CacheFile> entries = files.stream().map(CacheFile::of).sorted(Comparator.comparingLong(CacheFile::modified)).toList();
        long bytes = entries.stream().mapToLong(CacheFile::bytes).sum();
        for (final CacheFile entry : entries) {
            if (bytes <= maxBytes) {
                break;
            }
            if (entry.modified() < keepModifiedSince && !retained.contains(entry.path())) {
                try {
                    Files.deleteIfExists(entry.path());
                    bytes -= entry.bytes();
                } catch (final IOException | RuntimeException unavailable) {
                    // Another process may hold or have removed the file.
                }
            }
        }
    }

    private record CacheFile(Path path, long bytes, long modified) {

        private static CacheFile of(final Path path) {
            try {
                return new CacheFile(path, Files.size(path), Files.getLastModifiedTime(path).toMillis());
            } catch (final IOException missing) {
                return new CacheFile(path, 0, Long.MAX_VALUE);
            }
        }
    }
}
