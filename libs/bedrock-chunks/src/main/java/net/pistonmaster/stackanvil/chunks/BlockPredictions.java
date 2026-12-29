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
package net.pistonmaster.stackanvil.chunks;

import java.util.Collection;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

public class BlockPredictions<P> {

    private static final long UPDATE_SETTLE_NANOS = TimeUnit.MILLISECONDS.toNanos(50);
    private static final long RESPONSE_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(1);

    private final NavigableMap<Integer, Prediction> predictions = new TreeMap<>();

    public void add(final int sequence, final P clicked, final P placed, final long now) {
        if (sequence > 0) {
            // The previous placement can support the next one before BDS confirms it.
            // Its delayed update must not release both client predictions.
            final boolean chained = !this.predictions.isEmpty() && this.predictions.lastEntry().getValue().placed.equals(clicked);
            this.predictions.put(sequence, new Prediction(chained ? placed : clicked, placed, now + RESPONSE_TIMEOUT_NANOS));
        }
    }

    public void observeUpdates(final Collection<P> positions, final long now) {
        for (Prediction prediction : this.predictions.values()) {
            if (prediction.readyAt != Long.MAX_VALUE) {
                continue;
            }
            for (P position : positions) {
                if (prediction.clicked.equals(position) || prediction.placed.equals(position)) {
                    prediction.readyAt = now + UPDATE_SETTLE_NANOS;
                    break;
                }
            }
        }
    }

    public int pollAcknowledgement(final long now) {
        int sequence = -1;
        while (!this.predictions.isEmpty()) {
            final Prediction first = this.predictions.firstEntry().getValue();
            if (now < first.readyAt && now < first.deadline) {
                break;
            }
            sequence = this.predictions.pollFirstEntry().getKey();
        }
        return sequence;
    }

    private final class Prediction {

        private final P clicked;
        private final P placed;
        private final long deadline;
        private long readyAt = Long.MAX_VALUE;

        private Prediction(final P clicked, final P placed, final long deadline) {
            this.clicked = clicked;
            this.placed = placed;
            this.deadline = deadline;
        }

    }

}
