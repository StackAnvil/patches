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
package net.pistonmaster.stackanvil.containers;

/** Correlates result requests with the offer revision that produced them. */
public final class TradeSession {
    public record Result(int networkId, int crafts, int javaRevision, boolean changed, boolean continueQuickMove) {}
    private record Pending(int requestId, int networkId, int crafts, long revision, int javaRevision, boolean quickMove) {}

    private long revision;
    private Pending pending;

    public void offersReplaced() { revision++; }

    public boolean busy() { return pending != null; }

    public void begin(int requestId, int networkId, int crafts, int javaRevision, boolean quickMove) {
        if (busy()) throw new IllegalStateException("A trade is already pending");
        pending = new Pending(requestId, networkId, crafts, revision, javaRevision, quickMove);
    }

    /** Ignore unrelated responses. An intervening offer update already accounts for the stock change. */
    public Result respond(int requestId, boolean success, boolean closing) {
        Pending trade = pending;
        if (trade == null || trade.requestId != requestId) return null;
        pending = null;
        return new Result(trade.networkId, trade.crafts, trade.javaRevision,
                success && trade.revision == revision, success && trade.quickMove && !closing);
    }
}
