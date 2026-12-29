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
package net.pistonmaster.stackanvil.inventory;

/** Native transfer quantity decoding, after source validation and available-count resolution. */
public record NativeTransferQuantity(int kind, int value) {

    public static final NativeTransferQuantity ALL = new NativeTransferQuantity(1, 0);
    public static final NativeTransferQuantity HALF = new NativeTransferQuantity(1, 1);
    public static final NativeTransferQuantity ONE = new NativeTransferQuantity(1, 2);

    /**
     * Resolve the descriptor before source-count and destination-capacity limits are applied.
     * The native executor narrows its resolved available count to an unsigned byte here.
     * In particular, the one modes return one even for zero at this internal boundary;
     * callers must reject an empty source before decoding a transfer.
     */
    public int count(final int available) {
        final int count = available & 0xFF;
        return switch (this.kind) {
            case 0 -> Math.max(0, Math.min(count, this.value));
            case 1 -> switch (this.value) {
                case 0 -> count;
                case 1 -> (count + 1) >>> 1;
                case 2 -> 1;
                default -> 0;
            };
            case 2 -> switch (this.value) {
                case 0 -> count;
                case 1 -> 1;
                default -> 0;
            };
            default -> 0;
        };
    }

}
