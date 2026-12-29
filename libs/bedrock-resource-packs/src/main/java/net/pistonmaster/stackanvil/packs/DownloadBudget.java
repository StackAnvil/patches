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
package net.pistonmaster.stackanvil.packs;

public final class DownloadBudget {
    private final long maxDownloadedBytes;
    private long downloadedBytes;

    public DownloadBudget(long maxDownloadedBytes) {
        this.maxDownloadedBytes = maxDownloadedBytes;
    }

    public synchronized void reserve(final long bytes) {
        if (bytes < 0 || bytes > this.maxDownloadedBytes - this.downloadedBytes) {
            throw new IllegalStateException("Resource packs exceed the download limit of " + this.maxDownloadedBytes + " bytes");
        }
        this.downloadedBytes += bytes;
    }

    public synchronized void release(final long bytes) {
        this.downloadedBytes -= bytes;
    }

}
