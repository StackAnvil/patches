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

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class TransferPlanTest {

    @Test
    void transferMergesBeforeUsingAnEmptySlotAndLeavesBothInputsUntouched() {
        final Stack[] slots = new Stack[36];
        Arrays.setAll(slots, index -> new Stack(0));
        slots[9] = new Stack(63);
        final Stack source = new Stack(2);
        final var plan = NativeContainerTransfer.plan(source, slots, 64, (a, b) -> true, slot -> true);
        assertEquals(9, plan.destinationSlot());
        assertEquals(64, plan.destinationAfter().amount());
        assertEquals(1, plan.sourceAfter().amount());
        assertEquals(63, slots[9].amount());
        assertEquals(2, source.amount());
    }

    private static final class Stack implements InventoryStack<Stack> {

        private int count;

        Stack(int count) { this.count = count; }
        public int amount() { return count; }
        public void setAmount(int amount) { count = amount; }
        public boolean isEmpty() { return count == 0; }
        public boolean isDifferent(Stack other) { return false; }
        public Stack emptyStack() { return new Stack(0); }
        public Stack copy() { return new Stack(count); }
        public Integer netId() { return 1; }
        public int itemLockMode() { return 0; }
        public Object tag() { return null; }

    }

}
