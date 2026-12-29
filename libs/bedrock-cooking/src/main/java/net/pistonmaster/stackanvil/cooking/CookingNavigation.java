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
package net.pistonmaster.stackanvil.cooking;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Target cooking-controller transitions, independent of item and recipe authority. */
public final class CookingNavigation {

    private CookingNavigation() { }

    public static String tabLabel(final int tab, final boolean smoker, final boolean filtering) {
        return switch (tab) {
            case 1 -> "furnaceScreen.tab.food";
            case 2 -> "furnaceScreen.tab.items";
            case 3 -> "furnaceScreen.tab.blocks";
            case 4 -> !filtering ? "craftingScreen.tab.allRecipes"
                    : smoker ? "furnaceScreen.tab.search.filterSmoker" : "furnaceScreen.tab.search.filterFurnace";
            case 5 -> "craftingScreen.tab.survival";
            default -> "";
        };
    }

    public static List<Integer> tabs(final boolean forcedRecipeBook, final int food, final int items, final int blocks) {
        final List<Integer> tabs = new ArrayList<>(5);
        if (forcedRecipeBook) {
            tabs.add(4);
        }
        if (food > 0) {
            tabs.add(1);
        }
        if (items > 0) {
            tabs.add(2);
        }
        if (blocks > 0) {
            tabs.add(3);
        }
        tabs.add(forcedRecipeBook ? 5 : 4);
        return List.copyOf(tabs);
    }

    public static int tab(final boolean forcedRecipeBook, final int food, final int items, final int blocks,
                          final int current, final int delta) {
        final var tabs = tabs(forcedRecipeBook, food, items, blocks);
        final int index = tabs.indexOf(current);
        return index < 0 ? tabs.getFirst() : tabs.get(Math.floorMod(index + (delta > 0 ? 1 : -1), tabs.size()));
    }

    public static TabTransition moveTab(final boolean forcedRecipeBook, final int layout,
                                        final int food, final int items, final int blocks, final int current, final int delta) {
        if (!forcedRecipeBook && layout == 1) {
            return new TabTransition(current, false);
        }
        return new TabTransition(tab(forcedRecipeBook, food, items, blocks, current, delta), true);
    }

    public static LayoutTransition moveLayout(final boolean forcedRecipeBook, final int current, final int tab,
                                              final int savedTab, final boolean rememberInventory, final Direction direction) {
        Objects.requireNonNull(direction);
        if (forcedRecipeBook) {
            return new LayoutTransition(current, savedTab, false, false);
        }
        // Native retains Inventory (tab 5), independently of the selected recipe category.
        return new LayoutTransition(layout(false, current, direction), current == 1 && rememberInventory ? 5 : savedTab, true, true);
    }

    public static int layout(final boolean forcedRecipeBook, final int current, final Direction direction) {
        Objects.requireNonNull(direction);
        if (forcedRecipeBook) {
            return current;
        }
        final boolean advance = direction == Direction.NEXT ? current >= 0 : current >= 2;
        final int candidate = current + (direction == Direction.NEXT ? 1 : -1);
        return advance ? Integer.compareUnsigned(candidate, 3) < 0 ? candidate : 1 : 2;
    }

    public enum Direction {
        PREVIOUS, NEXT
    }

    public record TabTransition(int tab, boolean refresh) { }

    public record LayoutTransition(int layout, int savedTab, boolean clearHover, boolean refresh) { }

}
