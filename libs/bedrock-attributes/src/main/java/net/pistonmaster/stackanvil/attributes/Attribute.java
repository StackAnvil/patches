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
package net.pistonmaster.stackanvil.attributes;

import java.util.HashSet;
import java.util.Set;

public record Attribute(String name, float currentValue, float minValue, float maxValue, float defaultValue, float defaultMinValue, float defaultMaxValue, Modifier[] modifiers) {

    public enum Operation {
        OPERATION_ADDITION, OPERATION_MULTIPLY_BASE, OPERATION_MULTIPLY_TOTAL, OPERATION_CAP, TOTAL_OPERATIONS, OPERATION_INVALID
    }

    public enum Operand {
        OPERAND_MIN, OPERAND_MAX, OPERAND_CURRENT, TOTAL_OPERANDS, OPERAND_INVALID
    }

    public Attribute(final String name, final float currentValue, final float minValue, final float maxValue) {
        this(name, currentValue, minValue, maxValue, currentValue, minValue, maxValue, new Modifier[0]);
    }

    public Attribute withValue(final float value) {
        return new Attribute(this.name, value, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, this.modifiers);
    }

    public Attribute withModifiers(final Modifier[] modifiers) {
        return new Attribute(this.name, this.currentValue, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, modifiers);
    }

    public float computeClampedValue() {
        final float minValue = this.computeMinValue();
        final float maxValue = this.computeMaxValue();
        return this.currentValue < minValue ? minValue : Math.min(this.currentValue, maxValue);
    }

    public float computeCurrentValue() {
        return this.applyModifiers(this.defaultValue, Operand.OPERAND_CURRENT);
    }

    public float computeMinValue() {
        return Math.max(this.applyModifiers(this.minValue, Operand.OPERAND_MIN), this.minValue);
    }

    public float computeMaxValue() {
        return Math.min(this.applyModifiers(this.maxValue, Operand.OPERAND_MAX), this.maxValue);
    }

    private float applyModifiers(final float value, final Operand operand) {
        if (this.modifiers.length == 0) {
            return value;
        }

        float result = value;
        final Set<String> applied = new HashSet<>();
        for (Modifier modifier : this.modifiers) {
            if (modifier.operation == Operation.OPERATION_ADDITION && modifier.operand == operand && !applied.contains(modifier.name)) {
                result += modifier.amount;
                applied.add(modifier.name);
            }
        }
        applied.clear();
        final float base = result;
        for (Modifier modifier : this.modifiers) {
            if (modifier.operation == Operation.OPERATION_MULTIPLY_BASE && modifier.operand == operand && !applied.contains(modifier.name)) {
                result += base * modifier.amount;
                applied.add(modifier.name);
            }
        }
        applied.clear();
        for (Modifier modifier : this.modifiers) {
            if (modifier.operation == Operation.OPERATION_MULTIPLY_TOTAL && modifier.operand == operand && !applied.contains(modifier.name)) {
                result *= 1F + modifier.amount;
                applied.add(modifier.name);
            }
        }
        applied.clear();
        for (Modifier modifier : this.modifiers) {
            if (modifier.operation == Operation.OPERATION_CAP && modifier.operand == operand && !applied.contains(modifier.name)) {
                result = Math.min(result, modifier.amount);
                applied.add(modifier.name);
            }
        }
        return result;
    }

    public record Modifier(String id, String name, float amount, Operation operation, Operand operand, boolean isSerializable) {
    }

}
