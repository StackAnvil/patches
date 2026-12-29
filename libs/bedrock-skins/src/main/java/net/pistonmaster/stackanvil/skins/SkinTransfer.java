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
package net.pistonmaster.stackanvil.skins;

import java.io.ByteArrayOutputStream;
import java.util.UUID;

/** One ordered transfer per client connection. Allocate only bytes that actually arrive. */
public final class SkinTransfer {

    private UUID player;
    private UUID transfer;
    private boolean localPlayer;
    private int totalLength;
    private ByteArrayOutputStream bytes;

    public byte[] accept(final UUID playerId, final UUID transferId, final boolean local, final int total,
                         final int offset, final byte[] data) {
        if (playerId == null || transferId == null || total <= 0 || total > 64 * 1024 * 1024
                || offset < 0 || offset >= total || data == null || data.length == 0
                || data.length > 256 * 1024 || data.length > total - offset) {
            this.clear();
            throw new IllegalArgumentException("Invalid skin fragment bounds");
        }
        if (offset == 0) {
            this.clear();
            this.player = playerId;
            this.transfer = transferId;
            this.localPlayer = local;
            this.totalLength = total;
            this.bytes = new ByteArrayOutputStream(Math.min(this.totalLength, 256 * 1024));
        }
        if (this.bytes == null || !playerId.equals(this.player) || !transferId.equals(this.transfer)
                || local != this.localPlayer || total != this.totalLength || offset != this.bytes.size()) {
            this.clear();
            throw new IllegalArgumentException("Out-of-order native skin fragment");
        }
        this.bytes.writeBytes(data);
        if (this.bytes.size() != this.totalLength) {
            return null;
        }
        final byte[] result = this.bytes.toByteArray();
        this.clear();
        return result;
    }

    public void clear() {
        this.player = null;
        this.transfer = null;
        this.totalLength = 0;
        this.bytes = null;
    }
}
