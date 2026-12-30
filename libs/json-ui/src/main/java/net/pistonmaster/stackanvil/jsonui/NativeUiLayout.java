/*
 * This file is part of ViaFabricPlus Bedrock - https://github.com/ViaVersionAddons/viafabricplus-bedrock
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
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

package net.pistonmaster.stackanvil.jsonui;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Resolves authored anchors and content dimensions independently of the rendering backend. */
public final class NativeUiLayout {
    @FunctionalInterface
    public interface Dimensions {
        NativeUiDimension dimension(UiScene.Node node, String property, int axis);
    }

    private static final float LIMIT = 16384;
    /**
     * Native clamps each computed size and position to this range. An authored min_size or max_size replaces a size
     * bound; a position has none.
     */
    private static final float MINIMUM_VALUE = -32768, MAXIMUM_VALUE = 32767;
    /**
     * Native computes a size only after all of its dependencies. It leaves a cyclic size, and every size that
     * depends on it, unsolved without error, and the control keeps its stored size: 0 for a new control.
     */
    private static final float UNSOLVED = Float.NaN;
    private static final Size EMPTY = new Size(0, 0);
    private final Metrics metrics;
    private final Dimensions animations;
    private final Map<UiScene.Node, Map<Measurement, Size>> measured = new IdentityHashMap<>();
    private final Map<UiScene.Node, Boolean> visibleNodes = new IdentityHashMap<>();
    private static final Object NO_DIMENSION = new Object();
    private final Map<UiScene.Node, Object[]> dimensions = new IdentityHashMap<>();
    private final Map<UiScene.Node, GridWindow> windows = new IdentityHashMap<>();
    private Function<UiScene.Node, NativeUiCursorPlacement> placements;
    private final Map<UiScene.Node, CursorOffset> cursorOffsets = new IdentityHashMap<>();
    private final Map<UiScene.Node, Motion> motions = new IdentityHashMap<>();
    private final Map<UiScene.Node, Placement> placed = new IdentityHashMap<>();
    private int work;
    // The last solved tree before cursor placement, kept for partial updates.
    private Box unpositioned;
    private ScrollOrigin scrollOrigin;
    private Box scrolledView;
    private Rect viewport;
    private Map<UiScene.Node, Float> scroll = Map.of();
    private Set<UiScene.Node> hidden = Set.of();

    public NativeUiLayout(final Metrics metrics) {
        this(metrics, null);
    }

    public NativeUiLayout(final Metrics metrics, final Dimensions animations) {
        this.metrics = metrics;
        this.animations = animations;
    }

    /**
     * One pass reads each node's size, bounds and offset many times while it measures, places and checks sibling
     * rules. Animations change them only between passes, so the parsed values are kept until the next public call.
     */
    private NativeUiDimension dimensionValue(final UiScene.Node node, final String key, final int axis) {
        final int slot = switch (key) {
            case "size" -> 0;
            case "min_size" -> 2;
            case "max_size" -> 4;
            case "offset" -> 6;
            default -> -1;
        };
        if (slot < 0) return this.readDimension(node, key, axis);
        final Object[] values = this.dimensions.computeIfAbsent(node, _ -> new Object[8]);
        final Object cached = values[slot + axis];
        if (cached != null) return cached == NO_DIMENSION ? null : (NativeUiDimension) cached;
        final NativeUiDimension value = this.readDimension(node, key, axis);
        values[slot + axis] = value == null ? NO_DIMENSION : value;
        return value;
    }

    private NativeUiDimension readDimension(final UiScene.Node node, final String key, final int axis) {
        final NativeUiDimension animated = this.animations == null ? null : this.animations.dimension(node, key, axis);
        if (animated != null) return animated;
        final JsonElement pair = node.get(key);
        if (pair == null || !pair.isJsonArray() || pair.getAsJsonArray().size() != 2) return null;
        return NativeUiDimension.parse(pair.getAsJsonArray().get(axis));
    }

    public Box layout(final UiScene.Node node, final int width, final int height,
                      final Map<UiScene.Node, Float> scroll) {
        return this.layout(node, width, height, scroll, _ -> null);
    }

    public Box layout(final UiScene.Node node, final int width, final int height,
                      final Map<UiScene.Node, Float> scroll,
                      final Function<UiScene.Node, NativeUiCursorPlacement> placements) {
        this.placements = placements;
        this.work = 0;
        final Rect viewport = new Rect(0, 0, width, height);
        Set<UiScene.Node> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<Set<UiScene.Node>> states = new ArrayList<>();
        while (true) {
            this.dimensions.clear();
            this.measured.clear();
            this.placed.clear();
            this.motions.clear();
            this.visibleNodes.clear();
            this.windows.clear();
            this.cursorOffsets.clear();
            this.visibility(node, true, hidden);
            final Size size = this.measure(node, width, height);
            final Box result = this.place(node, viewport, size, 0, viewport, scroll, null);
            // Native scrollbar callbacks change computed visibility and schedule layout again.
            // Keep the declared dimensions intact so resize and content refresh can restore them.
            final Set<UiScene.Node> next = Collections.newSetFromMap(new IdentityHashMap<>());
            this.scrollVisibility(result, next);
            if (sameNodes(hidden, next)) {
                this.unpositioned = result;
                this.viewport = viewport;
                this.scroll = scroll;
                this.hidden = hidden;
                return this.cursorOffsets.isEmpty() ? result
                    : this.positionCursors(result, viewport, viewport, new IdentityHashMap<>());
            }
            if (states.stream().anyMatch(state -> sameNodes(state, next))) {
                throw new IllegalArgumentException("Native UI scrollbar layout does not settle");
            }
            states.add(hidden);
            hidden = next;
        }
    }

    /** Moves an already measured scroll view. A later pointer or button update must keep the new offset. */
    public boolean scrollTo(final UiScene.Node node, final float offset) {
        if (this.unpositioned == null || !node.scroll()) return false;
        final Box view = find(this.unpositioned, node);
        if (view == null) return false;
        // A resize, animation or button update can replace the view while the thumb is still captured.
        if (view != this.scrolledView) this.scrollOrigin = new ScrollOrigin(view, this.scroll.getOrDefault(node, 0F));
        final float next = Math.clamp(offset, 0, NativeUiScroll.maximum(view));
        final Box moved = this.scrollOrigin.move(this.unpositioned, next);
        if (moved == null) return false;
        this.unpositioned = moved;
        this.scrolledView = find(moved, node);
        this.scroll = new IdentityHashMap<>(this.scroll);
        this.scroll.put(node, next);
        return true;
    }

    /**
     * Places cursor-following controls at a new pointer position without solving the scene again. Native type-3
     * anchors only offset their own subtrees after layout, so the rest of the solved tree stays valid.
     */
    public Box reposition(final NativeUiCursorPlacement pointer) {
        if (this.unpositioned == null) throw new IllegalStateException("Native UI layout has not been solved");
        if (this.cursorOffsets.isEmpty()) return this.unpositioned;
        this.cursorOffsets.replaceAll((node, offset) -> new CursorOffset(pointer, offset.x, offset.y));
        return this.positionCursors(this.unpositioned, this.viewport, this.viewport, new IdentityHashMap<>());
    }

    /**
     * Applies changed button state visibility by placing each button's subtree again inside its solved bounds. A
     * native Button shows one state control at a time, and a button whose size does not depend on its children keeps
     * its bounds when the shown control changes. Returns {@code null} when a full layout is required instead.
     */
    public Box restate(final List<UiScene.Node> buttons, final NativeUiCursorPlacement pointer) {
        if (this.unpositioned == null) return null;
        this.work = 0;
        this.dimensions.clear();
        Box root = this.unpositioned;
        for (final var button : buttons) {
            if (!this.visibleNodes.getOrDefault(button, true)) continue;
            if (this.childDimension(button, 0) || this.childDimension(button, 1) || this.placesCursor(button)) return null;
            final Box box = find(root, button);
            if (box == null || !(box.bounds.width > 0) || !(box.bounds.height > 0)) return null;
            this.forgetMeasurements(button);
            for (final var child : button.children()) this.visibility(child, true, this.hidden);
            root = replace(root, button, this.resize(box, box.bounds, this.scroll));
        }
        this.unpositioned = root;
        return this.reposition(pointer);
    }

    /**
     * Applies animated offsets and sizes without solving the scene again. An offset only positions its control's
     * subtree inside the same parent, so that subtree is translated by the change in its clamped position. A size that
     * depends only on pixels and its parent's size is placed again inside the same parent, when no sibling or parent
     * size depends on it. Returns {@code null} when a full layout is required.
     */
    public Box animate(final Set<UiScene.Node> moved, final Set<UiScene.Node> resized, final NativeUiCursorPlacement pointer) {
        if (this.unpositioned == null) return null;
        this.work = 0;
        this.dimensions.clear();
        Box root = this.unpositioned;
        for (final var node : resized) {
            if (!this.visibleNodes.getOrDefault(node, true)) continue;
            for (final var other : resized) if (other != node && find(other, node)) return null;
            root = this.resizeAnimated(root, node);
            if (root == null) return null;
        }
        for (final var node : moved) {
            if (resized.contains(node) || !this.visibleNodes.getOrDefault(node, true)) continue;
            if (node.scroll() || node.flag("clips_children", false)) return null;
            for (final var other : moved) if (other != node && find(other, node)) return null;
            // A resized ancestor already placed this control at its current offset. A resized descendant was placed
            // inside its parent first and now moves with this control's subtree.
            if (resized.stream().anyMatch(other -> find(other, node))) continue;
            final Placement placement = this.placed.get(node);
            // Stacked controls ignore offsets.
            if (placement == null) continue;
            final float offsetX = this.offset(node, 0, placement.parentWidth, placement.size);
            final float offsetY = this.offset(node, 1, placement.parentHeight, placement.size);
            final float x = position(placement.anchorX + offsetX);
            final float y = position(placement.anchorY + offsetY);
            final float previousX = position(placement.anchorX + placement.offsetX);
            final float previousY = position(placement.anchorY + placement.offsetY);
            this.placed.put(node, new Placement(placement.parentWidth, placement.parentHeight, placement.size,
                placement.anchorX, placement.anchorY, offsetX, offsetY));
            final CursorOffset cursor = this.cursorOffsets.get(node);
            if (cursor != null) this.cursorOffsets.put(node, new CursorOffset(cursor.placement, offsetX, offsetY));
            if (x == previousX && y == previousY) continue;
            final Box box = find(root, node);
            if (box == null) return null;
            // Shift from the original geometry. Adding frame deltas can move a settled label across a pixel boundary.
            // A scroll, resize or control update replaces the immutable box and starts a new motion.
            Motion motion = this.motions.get(node);
            if (motion == null || motion.current != box) motion = new Motion(box, box, previousX, previousY);
            final Box movedBox = translated(motion.origin, x - motion.x, y - motion.y, box.clip);
            this.motions.put(node, new Motion(motion.origin, movedBox, motion.x, motion.y));
            root = replace(root, node, movedBox);
        }
        this.unpositioned = root;
        return this.reposition(pointer);
    }

    private Box resizeAnimated(final Box root, final UiScene.Node node) {
        final Placement placement = this.placed.get(node);
        final Box parent = parent(root, node);
        if (placement == null || parent == null) return null;
        final var container = parent.node;
        if (container.type().equals("stack_panel") || container.type().equals("grid") || container.scroll()
                || this.childDimension(container, 0) || this.childDimension(container, 1)) return null;
        for (final var sibling : container.children()) if (this.siblingDimension(sibling)) return null;
        if (node.flag("inherit_max_sibling_width", false) || node.flag("inherit_max_sibling_height", false)) return null;
        for (final String bound : List.of("min_size", "max_size"))
            for (int axis = 0; axis < 2; axis++) if (this.dimensionValue(node, bound, axis) != null) return null;
        final float width = this.parentSized(node, 0, placement.parentWidth);
        final float height = this.parentSized(node, 1, placement.parentHeight);
        if (Float.isNaN(width) || Float.isNaN(height)) return null;
        final Box box = find(root, node);
        if (box == null) return null;
        final Rect parentRect = new Rect(box.bounds.x - position(placement.anchorX + placement.offsetX),
            box.bounds.y - position(placement.anchorY + placement.offsetY), placement.parentWidth, placement.parentHeight);
        this.forgetMeasurements(node);
        this.cursorOffsets.keySet().removeIf(cursor -> cursor == node || find(node, cursor));
        final Box placed = this.place(node, parentRect, new Size(width, height), parent.layer, parent.clip, this.scroll, container);
        // A panel's content extent is its largest child, which this size can change.
        final List<Box> children = parent.children.stream().map(child -> child.node == node ? placed : child).toList();
        float contentWidth = 0, contentHeight = 0;
        for (final Box child : children) {
            contentWidth = Math.max(contentWidth, child.bounds.width);
            contentHeight = Math.max(contentHeight, child.bounds.height);
        }
        return replace(root, container, new Box(container, parent.bounds, parent.clip, new Size(contentWidth, contentHeight),
            parent.scrollViewport, parent.layer, children));
    }

    /** A size made only of pixels and parent percentages, or NaN when it depends on anything else. */
    private float parentSized(final UiScene.Node node, final int axis, final float parent) {
        final var size = this.dimensionValue(node, "size", axis);
        if (size == null) return UNSOLVED;
        for (final var unit : NativeUiDimension.Unit.values())
            if (unit != NativeUiDimension.Unit.PIXELS && unit != NativeUiDimension.Unit.PARENT && size.uses(unit)) return UNSOLVED;
        final float value = size.resolve(parent, 0, 0, 0, 0, 0, 0);
        return Float.isNaN(value) ? UNSOLVED : value > MAXIMUM_VALUE ? MAXIMUM_VALUE : Math.max(value, MINIMUM_VALUE);
    }

    private static Box parent(final Box box, final UiScene.Node node) {
        for (final Box child : box.children) {
            if (child.node == node) return box;
            final Box found = parent(child, node);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean find(final UiScene.Node ancestor, final UiScene.Node node) {
        for (final var child : ancestor.children()) if (child == node || find(child, node)) return true;
        return false;
    }

    private record Motion(Box origin, Box current, float x, float y) {}

    private record Placement(float parentWidth, float parentHeight, Size size, float anchorX, float anchorY, float offsetX, float offsetY) {}

    private boolean placesCursor(final UiScene.Node node) {
        if (this.cursorOffsets.containsKey(node) || this.placements.apply(node) != null) return true;
        for (final var child : node.children()) if (this.placesCursor(child)) return true;
        return false;
    }

    private void forgetMeasurements(final UiScene.Node node) {
        this.measured.remove(node);
        for (final var child : node.children()) this.forgetMeasurements(child);
    }

    private static Box find(final Box box, final UiScene.Node node) {
        if (box.node == node) return box;
        for (final Box child : box.children) {
            final Box found = find(child, node);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean sameNodes(final Set<UiScene.Node> first, final Set<UiScene.Node> second) {
        return first.size() == second.size() && first.stream().allMatch(second::contains);
    }

    private void scrollVisibility(final Box box, final Set<UiScene.Node> hidden) {
        if (!this.visibleNodes.getOrDefault(box.node, true)) return;
        if (box.node.scroll() && !box.node.flag("scrollbar_always_visible", false) && NativeUiScroll.maximum(box) == 0) {
            final Box panel = NativeUiScroll.descendant(box, box.node.string("scroll_box_and_track_panel", ""));
            if (panel != null && List.of("scroll_content", "scroll_view_port", "scrollbar_track", "scrollbar_box").stream()
                    .allMatch(property -> NativeUiScroll.descendant(box, box.node.string(property, "")) != null)) {
                hidden.add(panel.node);
            }
        }
        for (final var child : box.children) this.scrollVisibility(child, hidden);
    }

    private void visibility(final UiScene.Node node, final boolean inherited, final Set<UiScene.Node> hidden) {
        final boolean visible = inherited && node.flag("visible", true) && !node.flag("ignored", false) && !hidden.contains(node);
        this.visibleNodes.put(node, visible);
        final var window = GridWindow.from(node);
        if (window != null) this.windows.put(node, window);
        for (final var child : node.children()) this.visibility(child, visible, hidden);
    }

    private Size measure(final UiScene.Node node, final float parentWidth, final float parentHeight) {
        return this.measure(node, new Measurement(parentWidth, parentHeight, 0, 0, parentWidth, parentHeight));
    }

    private Size measure(final UiScene.Node node, final Measurement environment) {
        // The native visibility setter resets computed size metrics without changing authored dimensions.
        if (!this.visibleNodes.getOrDefault(node, true)) return EMPTY;
        final Map<Measurement, Size> cache = this.measured.computeIfAbsent(node, _ -> new HashMap<>());
        final Size previous = cache.get(environment);
        if (previous != null) return previous;
        if (++this.work > 65536) throw new IllegalArgumentException("Native UI layout exceeds work limits");
        final boolean container = switch (node.type()) {
            case "screen", "panel", "input_panel", "factory", "collection_panel", "scroll_view", "scroll_track", "scrollbar_box", "button", "toggle", "edit_box" -> true;
            // An unsized manual grid fills its parent like a panel. The enchanting table's dust grid relies on this
            // to place one dust icon beside each of its three option rows.
            case "grid" -> node.string("grid_item_template", "").isEmpty();
            default -> false;
        };
        final boolean inventoryButton = node.type().equals("button") && node.has("inventory_actions");
        final boolean image = node.type().equals("image");
        final boolean ratioSize = image && node.flag("default_size_scales_to_ratio", false);
        final Size intrinsic = container || inventoryButton || image && !ratioSize
            ? new Size(environment.defaultWidth, environment.defaultHeight) : this.metrics.intrinsic(node);
        final boolean defaultWidthAxis = defaultSize(node, 0);
        final boolean defaultHeightAxis = defaultSize(node, 1);
        final boolean childWidth = childDimension(node, 0);
        final boolean childHeight = childDimension(node, 1);
        final boolean stack = node.type().equals("stack_panel");
        final boolean vertical = !node.string("orientation", "vertical").equals("horizontal");
        final boolean templateGrid = node.type().equals("grid") && !node.string("grid_item_template", "").isEmpty();
        // Placement measures children at the solved size. Descend earlier only if they can change this size.
        final boolean needsContent = childWidth || childHeight
                || stack && (vertical ? defaultHeightAxis : defaultWidthAxis)
                || templateGrid && (defaultWidthAxis || defaultHeightAxis);
        // A size that depends on its children starts unsolved, so a child that depends on it stays unsolved too.
        float width = pin(environment.pinnedWidth, childWidth ? UNSOLVED : intrinsic.width);
        float height = pin(environment.pinnedHeight, childHeight ? UNSOLVED : intrinsic.height);
        for (int pass = 0; pass < 3; pass++) {
            final float previousWidth = width, previousHeight = height;
            // Resolve dimensions independent of children before descending. Measuring at the
            // inherited extent first multiplies speculative passes through nested content panels.
            if (!defaultWidthAxis && !childWidth) {
                width = dimension(node, "size", 0, environment, width, height, 0, 0, intrinsic.width);
                width = pin(environment.pinnedWidth, constrain(node, 0, width, environment, width, height, 0, 0));
            }
            if (!defaultHeightAxis && !childHeight) {
                height = dimension(node, "size", 1, environment, width, height, 0, 0, intrinsic.height);
                height = pin(environment.pinnedHeight, constrain(node, 1, height, environment, width, height, 0, 0));
            }
            final List<Size> children = needsContent ? this.activeState(node, this.children(node, width, height)) : List.of();
            final Size content = needsContent ? this.content(node, children, width, height) : EMPTY;
            // Native %c sums child dimensions independently of their placement and stack axis.
            // Keep spatial content extents separate for default sizing and scrolling.
            final Size childDimensions = children.isEmpty() || node.type().equals("grid") ? content : new Size(
                children.stream().map(Size::width).reduce(0F, Float::sum),
                children.stream().map(Size::height).reduce(0F, Float::sum));
            final float maximumWidth = !childWidth ? 0 : children.stream().map(Size::width).max(Float::compare).orElse(0F);
            final float maximumHeight = !childHeight ? 0 : children.stream().map(Size::height).max(Float::compare).orElse(0F);
            final float defaultWidth = ratioSize && defaultWidthAxis && !defaultHeightAxis && intrinsic.height > 0
                ? height * intrinsic.width / intrinsic.height
                : stack ? vertical ? environment.width : content.width
                // A template grid without a size spans its columns, as it already spans its rows for height.
                : templateGrid ? content.width : intrinsic.width;
            width = dimension(node, "size", 0, environment, width, height, childDimensions.width, maximumWidth, defaultWidth);
            width = pin(environment.pinnedWidth, constrain(node, 0, width, environment, width, height, childDimensions.width, maximumWidth));
            final float intrinsicHeight = container || inventoryButton || stack || image ? intrinsic.height
                : Float.isNaN(width) ? UNSOLVED : this.metrics.constrained(node, width).height;
            final float defaultHeight = ratioSize && defaultHeightAxis && !defaultWidthAxis && intrinsic.width > 0
                ? width * intrinsic.height / intrinsic.width
                : stack ? vertical ? content.height : environment.height
                : templateGrid ? content.height : intrinsicHeight;
            height = dimension(node, "size", 1, environment, width, height, childDimensions.height, maximumHeight, defaultHeight);
            height = pin(environment.pinnedHeight, constrain(node, 1, height, environment, width, height, childDimensions.height, maximumHeight));
            if (Float.compare(width, previousWidth) == 0 && Float.compare(height, previousHeight) == 0) break;
        }
        final Size result = new Size(width, height);
        cache.put(environment, result);
        return result;
    }

    /**
     * A native Button shows one state control at a time, so only that state counts toward %c and maximum child sizes.
     * Without retained state visibility, the first visible control in default, hover, pressed, locked order is shown.
     */
    private List<Size> activeState(final UiScene.Node node, final List<Size> children) {
        if (!node.type().equals("button")) return children;
        final List<String> states = new ArrayList<>();
        for (final String property : List.of("default_control", "hover_control", "pressed_control", "locked_control")) {
            final String name = node.string(property, "");
            if (!name.isEmpty() && !states.contains(name)) states.add(name);
        }
        String active = null;
        for (final String state : states) {
            for (final var child : node.children()) {
                if (child.name().equals(state) && this.visibleNodes.getOrDefault(child, true)) {
                    active = state;
                    break;
                }
            }
            if (active != null) break;
        }
        if (active == null) return children;
        final List<Size> result = new ArrayList<>(children);
        for (int i = 0; i < result.size(); i++) {
            final String name = node.children().get(i).name();
            if (states.contains(name) && !name.equals(active)) result.set(i, EMPTY);
        }
        return result;
    }

    private boolean childDimension(final UiScene.Node node, final int axis) {
        for (final String key : List.of("size", "min_size", "max_size")) {
            final var value = this.dimensionValue(node, key, axis);
            if (value != null && (value.uses(NativeUiDimension.Unit.CHILDREN) || value.uses(NativeUiDimension.Unit.MAX_CHILD))) return true;
        }
        return false;
    }

    private boolean defaultSize(final UiScene.Node node, final int axis) {
        final var size = this.dimensionValue(node, "size", axis);
        return size == null || size.uses(NativeUiDimension.Unit.DEFAULT);
    }

    private List<Size> children(final UiScene.Node node, final float width, final float height) {
        // Grid percentages use the complete grid, while default dimensions inherit a single cell. Nested controls
        // then inherit that measured cell. Manual grids follow the same rule: the native smithing screen places each
        // unsized slot panel of its [9, 1] recipe grid in its own column, while sized armor cells keep their extent.
        final float availableWidth = width;
        final float availableHeight = height;
        final List<Size> result = new ArrayList<>();
        final List<Measurement> environments = new ArrayList<>();
        final Grid collection = node.type().equals("grid") ? this.grid(node, width, height) : null;
        final float defaultWidth = collection == null ? width : width / collection.columns;
        final float defaultHeight = collection == null ? height : height / collection.rows;
        for (final var child : node.children()) {
            environments.add(new Measurement(availableWidth, availableHeight, 0, 0, defaultWidth, defaultHeight));
            result.add(this.measure(child, environments.getLast()));
        }
        for (int i = 0; i < result.size(); i++) {
            final var child = node.children().get(i);
            if (!siblingDimension(child)) continue;
            final Size sibling = this.siblingExtent(node, result, i);
            environments.set(i, new Measurement(availableWidth, availableHeight, sibling.width, sibling.height, defaultWidth, defaultHeight));
            result.set(i, this.measure(child, environments.get(i)));
        }
        if (node.type().equals("stack_panel")) {
            final boolean vertical = !node.string("orientation", "vertical").equals("horizontal");
            final int axis = vertical ? 1 : 0;
            float used = 0;
            int fills = 0;
            for (int i = 0; i < result.size(); i++) {
                if (!this.visibleNodes.getOrDefault(node.children().get(i), true)) continue;
                if (fill(node.children().get(i), axis)) fills++;
                else used += vertical ? result.get(i).height : result.get(i).width;
            }
            if (fills > 0) {
                final float remainder = Math.max(0, (vertical ? height : width) - used) / fills;
                for (int i = 0; i < result.size(); i++) {
                    final var child = node.children().get(i);
                    if (!this.visibleNodes.getOrDefault(child, true) || !fill(child, axis)) continue;
                    final Size sibling = siblingDimension(child) ? this.siblingExtent(node, result, i) : EMPTY;
                    final float fillWidth = vertical ? availableWidth : remainder;
                    final float fillHeight = vertical ? remainder : availableHeight;
                    environments.set(i, new Measurement(fillWidth, fillHeight, sibling.width, sibling.height, fillWidth, fillHeight));
                    result.set(i, this.measure(child, environments.get(i)));
                }
            }
        }
        this.inheritMaximumSiblingSizes(node, result, environments);
        return result;
    }

    /**
     * After the solve, native raises each solved size flagged inherit_max_sibling_width or _height to the largest
     * size on that axis among all of the parent's children, using the sizes from before any of them changed
     * (0x140509cd0 with 0x14051b220). The control keeps that size, and native solves its dependents again.
     */
    private void inheritMaximumSiblingSizes(final UiScene.Node node, final List<Size> sizes,
                                            final List<Measurement> environments) {
        final List<Size> solved = List.copyOf(sizes);
        for (int i = 0; i < solved.size(); i++) {
            final var child = node.children().get(i);
            if (!this.visibleNodes.getOrDefault(child, true)) continue;
            final Size own = solved.get(i);
            final boolean inheritWidth = child.flag("inherit_max_sibling_width", false) && !Float.isNaN(own.width);
            final boolean inheritHeight = child.flag("inherit_max_sibling_height", false) && !Float.isNaN(own.height);
            if (!inheritWidth && !inheritHeight) continue;
            float width = own.width, height = own.height;
            for (final Size sibling : solved) {
                width = Math.max(width, stored(sibling.width));
                height = Math.max(height, stored(sibling.height));
            }
            final Measurement environment = environments.get(i);
            sizes.set(i, this.measure(child, new Measurement(environment.width, environment.height, environment.siblingWidth,
                environment.siblingHeight, environment.defaultWidth, environment.defaultHeight,
                inheritWidth ? width : UNSOLVED, inheritHeight ? height : UNSOLVED)));
        }
    }

    private static float pin(final float pinned, final float value) {
        return Float.isNaN(pinned) ? value : pinned;
    }

    /**
     * Native %sm takes the largest size among all of the parent's children, skipping each child whose own size on
     * that axis starts with %sm (term builder 0x14050ef34). Sibling %sm controls therefore never size each other.
     * The control itself counts unless its own size starts with %sm, so a "10px + 100%sm" size depends on itself
     * and stays unsolved, as does every %sm size that depends on it.
     */
    private Size siblingExtent(final UiScene.Node node, final List<Size> sizes, final int index) {
        float width = 0, height = 0;
        for (int other = 0; other < sizes.size(); other++) {
            final var sibling = node.children().get(other);
            final Size size = other == index ? new Size(UNSOLVED, UNSOLVED) : sizes.get(other);
            if (!this.siblingSized(sibling, 0)) width = Math.max(width, size.width);
            if (!this.siblingSized(sibling, 1)) height = Math.max(height, size.height);
        }
        return new Size(width, height);
    }

    private boolean siblingSized(final UiScene.Node node, final int axis) {
        final var size = this.dimensionValue(node, "size", axis);
        return size != null && size.leadingUnit() == NativeUiDimension.Unit.SIBLING;
    }

    private boolean fill(final UiScene.Node node, final int axis) {
        final var size = this.dimensionValue(node, "size", axis);
        return size != null && size.uses(NativeUiDimension.Unit.FILL);
    }

    private boolean siblingDimension(final UiScene.Node node) {
        for (final String key : List.of("size", "min_size", "max_size")) for (int axis = 0; axis < 2; axis++) {
            final var value = this.dimensionValue(node, key, axis);
            if (value != null && value.uses(NativeUiDimension.Unit.SIBLING)) return true;
        }
        return false;
    }

    private Size content(final UiScene.Node node, final List<Size> children, final float parentWidth, final float parentHeight) {
        float width = 0, height = 0;
        final boolean vertical = !node.string("orientation", "vertical").equals("horizontal");
        if (node.type().equals("grid")) {
            final Grid grid = this.grid(node, parentWidth, parentHeight);
            final var window = this.windows.get(node);
            if (window != null) {
                for (final var child : children)
                    if (child.width != window.cellWidth() || child.height != window.cellHeight())
                        throw new IllegalArgumentException("Native collection cell geometry changed");
                return new Size(grid.columns * window.cellWidth(), grid.rows * window.cellHeight());
            }
            final Map<Integer, Float> widths = new HashMap<>();
            final Map<Integer, Float> heights = new HashMap<>();
            for (int i = 0; i < children.size(); i++) {
                final int[] position = grid.position(node.children().get(i), i);
                final int column = position[0], row = position[1];
                widths.merge(column, children.get(i).width, Math::max);
                heights.merge(row, children.get(i).height, Math::max);
            }
            for (final float value : widths.values()) width += value;
            for (final float value : heights.values()) height += value;
        } else for (final Size child : children) {
            if (node.type().equals("stack_panel") && !vertical) width += child.width;
            else width = Math.max(width, child.width);
            if (node.type().equals("stack_panel") && vertical) height += child.height;
            else height = Math.max(height, child.height);
        }
        return new Size(width, height);
    }

    private Box place(final UiScene.Node node, final Rect parent, final Size measured, final float parentLayer,
                      final Rect parentClip, final Map<UiScene.Node, Float> scroll, final UiScene.Node container) {
        final Size size = stored(measured);
        if (!this.visibleNodes.getOrDefault(node, true)) {
            final Rect bounds = new Rect(parent.x, parent.y, 0, 0);
            return new Box(node, bounds, parentClip, EMPTY, bounds, parentLayer,
                node.children().stream().map(child -> this.place(child, bounds, EMPTY, parentLayer, parentClip, scroll, node)).toList());
        }
        final String defaultAnchor = container != null && container.type().equals("grid")
                && container.string("grid_item_template", "").isEmpty() ? "top_left" : "center";
        final float[] from = anchor(node.string("anchor_from", defaultAnchor), defaultAnchor);
        final float[] to = anchor(node.string("anchor_to", defaultAnchor), defaultAnchor);
        // Stack panels own child positions and only apply anchors when explicitly enabled.
        final boolean stacked = container != null && container.type().equals("stack_panel");
        final boolean anchored = !stacked || container.flag("use_child_anchors", false);
        final float offsetX = stacked ? 0 : offset(node, 0, parent.width, size);
        final float offsetY = stacked ? 0 : offset(node, 1, parent.height, size);
        final float anchorX = anchored ? parent.width * from[0] - size.width * to[0] : 0;
        final float anchorY = anchored ? parent.height * from[1] - size.height * to[1] : 0;
        final float x = parent.x + position(anchorX + offsetX);
        final float y = parent.y + position(anchorY + offsetY);
        if (!stacked) this.placed.put(node, new Placement(parent.width, parent.height, size, anchorX, anchorY, offsetX, offsetY));
        final NativeUiCursorPlacement placement = this.placements.apply(node);
        if (placement != null) this.cursorOffsets.put(node, new CursorOffset(placement, offsetX, offsetY));
        final Rect bounds = new Rect(x, y, size.width, size.height);
        final Rect clip = node.scroll() || node.flag("clips_children", false) ? parentClip.intersect(bounds) : parentClip;
        // Children measure against the solved state, so a child of an unsolved control stays unsolved.
        final List<Size> sizes = this.children(node, measured.width, measured.height);
        final List<Size> storedSizes = sizes.stream().map(NativeUiLayout::stored).toList();
        Size content = this.content(node, storedSizes, size.width, size.height);
        final String contentName = node.string("scroll_content", "");
        final boolean horizontalScroll = node.string("scroll_direction", "vertical").equals("horizontal");
        final float scrollAmount = node.scroll() && contentName.isEmpty()
            ? Math.clamp(scroll.getOrDefault(node, 0F), 0, Math.max(0,
                horizontalScroll ? content.width - size.width : content.height - size.height)) : 0;
        final float scrollX = horizontalScroll ? scrollAmount : 0, scrollY = horizontalScroll ? 0 : scrollAmount;
        final float layer = parentLayer + node.number("layer", 0);
        final List<Box> children = new ArrayList<>();
        final boolean vertical = !node.string("orientation", "vertical").equals("horizontal");
        final Grid grid = this.grid(node, size.width, size.height);
        final float cellWidth = size.width / grid.columns;
        final float cellHeight = contentDimension(node, 1) ? content.height / grid.rows : size.height / grid.rows;
        float cursor = 0;
        for (int i = 0; i < node.children().size(); i++) {
            final UiScene.Node child = node.children().get(i);
            final Size childSize = storedSizes.get(i);
            final Rect childParent;
            if (node.type().equals("stack_panel")) {
                childParent = vertical ? new Rect(x - scrollX, y + cursor - scrollY, size.width, childSize.height)
                    : new Rect(x + cursor - scrollX, y - scrollY, childSize.width, size.height);
                if (this.visibleNodes.getOrDefault(child, true)) cursor += vertical ? childSize.height : childSize.width;
            } else if (node.type().equals("grid")) {
                final int[] position = grid.position(child, i);
                childParent = new Rect(x + position[0] * cellWidth - scrollX, y + position[1] * cellHeight - scrollY,
                    grid.manual ? size.width : cellWidth, grid.manual ? size.height : cellHeight);
            } else childParent = new Rect(x - scrollX, y - scrollY, size.width, size.height);
            children.add(this.place(child, childParent, sizes.get(i), layer, clip, scroll, node));
        }
        Rect viewport = bounds;
        if (node.scroll() && !contentName.isEmpty()) {
            final Box contentBox = descendant(children, contentName);
            final Box viewportBox = descendant(children, node.string("scroll_view_port", ""));
            if (contentBox != null) {
                viewport = viewportBox == null ? bounds : viewportBox.bounds;
                content = new Size(Math.max(contentBox.bounds.width, contentBox.content.width),
                    Math.max(contentBox.bounds.height, contentBox.content.height));
                final Box thumb = descendant(children, node.string("scrollbar_box", ""));
                final boolean horizontal = thumb != null && thumb.node.string("draggable", "vertical").equals("horizontal");
                final float amount = Math.clamp(scroll.getOrDefault(node, 0F), 0, Math.max(0,
                    horizontal ? content.width - viewport.width : content.height - viewport.height));
                final Rect contentClip = clip.intersect(viewport);
                for (int i = 0; i < children.size(); i++)
                    children.set(i, scrollContent(children.get(i), contentBox.node, horizontal ? -amount : 0, horizontal ? 0 : -amount, contentClip));
            }
        }
        Box result = new Box(node, bounds, clip, content, viewport, layer, List.copyOf(children));
        if (node.scroll()) {
            final var model = NativeUiScroll.model(result, scroll.getOrDefault(node, 0F));
            if (model != null) result = replace(result, model.originalThumb().node,
                this.resize(model.originalThumb(), model.thumb(), scroll));
        }
        return result;
    }

    private Box positionCursors(Box box, final Rect parent, Rect inheritedClip,
                                final Map<UiScene.Node, Rect> contentClips) {
        final Rect contentClip = contentClips.get(box.node);
        if (contentClip != null) inheritedClip = inheritedClip.intersect(contentClip);
        final CursorOffset cursor = this.cursorOffsets.get(box.node);
        if (cursor != null) {
            final Size offset = cursor.placement.offset(box.node, box.bounds, parent, cursor.x, cursor.y);
            if (offset != null) box = translated(box, offset.width - cursor.x, offset.height - cursor.y, inheritedClip);
        }
        final Rect bounds = box.bounds;
        final Rect clip = box.node.scroll() || box.node.flag("clips_children", false) ? inheritedClip.intersect(bounds) : inheritedClip;
        if (box.node.scroll()) {
            final Box content = descendant(box.children, box.node.string("scroll_content", ""));
            if (content != null) contentClips.put(content.node, clip.intersect(box.scrollViewport));
        }
        // Native requests use the actual parent control after layout, not a grid's
        // virtual cell or the unscrolled child origin.
        final List<Box> children = new ArrayList<>(box.children.size());
        boolean changed = !clip.equals(box.clip);
        for (final Box child : box.children) {
            final Box placed = this.positionCursors(child, bounds, clip, contentClips);
            changed |= placed != child;
            children.add(placed);
        }
        // Unchanged subtrees keep their boxes, so identity caches of draws, input and geometry stay valid.
        return changed ? new Box(box.node, bounds, clip, box.content, box.scrollViewport, box.layer, List.copyOf(children)) : box;
    }

    private record CursorOffset(NativeUiCursorPlacement placement, float x, float y) {}

    private Box resize(final Box box, final Rect bounds, final Map<UiScene.Node, Float> scroll) {
        final List<Size> sizes = this.children(box.node, bounds.width, bounds.height);
        final List<Box> children = new ArrayList<>();
        for (int i = 0; i < sizes.size(); i++)
            children.add(this.place(box.node.children().get(i), bounds, sizes.get(i), box.layer, box.clip, scroll, box.node));
        return new Box(box.node, bounds, box.clip, this.content(box.node, sizes.stream().map(NativeUiLayout::stored).toList(), bounds.width, bounds.height),
            bounds, box.layer, List.copyOf(children));
    }

    /** Copies only the path to {@code target}. Other subtrees keep their boxes. */
    private static Box replace(final Box box, final UiScene.Node target, final Box replacement) {
        if (box.node == target) return replacement;
        List<Box> children = null;
        for (int index = 0; index < box.children.size(); index++) {
            final Box child = box.children.get(index);
            final Box replaced = replace(child, target, replacement);
            if (replaced == child) continue;
            if (children == null) children = new ArrayList<>(box.children);
            children.set(index, replaced);
        }
        return children == null ? box : new Box(box.node, box.bounds, box.clip, box.content, box.scrollViewport, box.layer, List.copyOf(children));
    }

    private static Box descendant(final List<Box> children, final String name) {
        if (name.isEmpty()) return null;
        for (final Box child : children) {
            if (child.node.name().equals(name)) return child;
            if (child.node.scroll()) continue;
            final Box nested = descendant(child.children, name);
            if (nested != null) return nested;
        }
        return null;
    }

    /** Translate from the original placement so repeated fractional deltas do not accumulate rounding errors. */
    public record ScrollOrigin(Box view, float offset) {
        public Box move(final Box root, final float next) {
            final Box content = descendant(this.view.children, this.view.node.string("scroll_content", ""));
            if (content == null) return null;
            final var model = NativeUiScroll.model(this.view, next);
            final boolean horizontal = NativeUiScroll.horizontal(this.view);
            final float delta = Math.min(this.offset, NativeUiScroll.maximum(this.view)) - next;
            final Rect clip = this.view.clip.intersect(this.view.scrollViewport);
            Box moved = replace(this.view, content.node, translated(content, horizontal ? delta : 0, horizontal ? 0 : delta, clip));
            if (model != null) {
                final Box thumb = model.originalThumb();
                if (find(content, thumb.node) != null || find(thumb, content.node) != null) return null;
                final Rect bounds = model.thumb();
                moved = replace(moved, thumb.node, translated(thumb, bounds.x - thumb.bounds.x, bounds.y - thumb.bounds.y, thumb.clip));
            }
            return replace(root, this.view.node, moved);
        }
    }

    private static Box scrollContent(final Box box, final UiScene.Node content, final float x, final float y, final Rect clip) {
        if (box.node == content) return translated(box, x, y, clip);
        return new Box(box.node, box.bounds, box.clip, box.content, box.scrollViewport, box.layer,
            box.children.stream().map(child -> scrollContent(child, content, x, y, clip)).toList());
    }

    private static Box translated(final Box box, final float x, final float y, final Rect parentClip) {
        final Rect bounds = new Rect(box.bounds.x + x, box.bounds.y + y, box.bounds.width, box.bounds.height);
        final Rect clip = box.node.scroll() || box.node.flag("clips_children", false) ? parentClip.intersect(bounds) : parentClip;
        final Rect viewport = new Rect(box.scrollViewport.x + x, box.scrollViewport.y + y, box.scrollViewport.width, box.scrollViewport.height);
        return new Box(box.node, bounds, clip, box.content, viewport, box.layer,
            box.children.stream().map(child -> translated(child, x, y, clip)).toList());
    }

    /**
     * Applies the native bounds: a larger sum takes the maximum, and a smaller one rises to the minimum. A minimum
     * above the maximum therefore wins only when the sum is at or below the maximum. Nothing raises a negative size
     * to zero; such a control has no visible area, so it draws nothing and takes no input.
     */
    private float constrain(final UiScene.Node node, final int axis, final float size,
                                   final Measurement environment, final float width, final float height,
                                   final float content, final float maximum) {
        final float lower = this.bound(node, "min_size", axis, environment, width, height, content, maximum, MINIMUM_VALUE);
        final float upper = this.bound(node, "max_size", axis, environment, width, height, content, maximum, MAXIMUM_VALUE);
        if (Float.isNaN(size) || Float.isNaN(lower) || Float.isNaN(upper)) return UNSOLVED;
        return size > upper ? upper : Math.max(size, lower);
    }

    private float bound(final UiScene.Node node, final String key, final int axis,
                        final Measurement environment, final float width, final float height,
                        final float content, final float maximum, final float fallback) {
        final var value = this.dimensionValue(node, key, axis);
        return value == null || !value.hasTerms() ? fallback
            : this.dimension(node, key, axis, environment, width, height, content, maximum, fallback);
    }

    private float dimension(final UiScene.Node node, final String key, final int axis,
                                   final Measurement environment, final float width, final float height,
                                   final float content, final float maximum, final float fallback) {
        final NativeUiDimension dimension = this.dimensionValue(node, key, axis);
        if (dimension == null) return fallback;
        final float parent = axis == 0 ? environment.width : environment.height;
        final float sibling = axis == 0 ? environment.siblingWidth : environment.siblingHeight;
        // Native stores a negative sum as computed (setter 0x140512a30), so dependents see it. NaN stays unsolved,
        // and overflow reaches the native range in constrain.
        return dimension.resolve(parent, content, maximum, width, height, sibling, fallback);
    }

    public static float dimension(final JsonElement value, final float parent, final float content, final float maximum) {
        return dimension(value, parent, content, maximum, parent, parent, maximum, 0);
    }

    private static float dimension(final JsonElement value, final float parent, final float content, final float maximum,
                                   final float width, final float height, final float sibling, final float fallback) {
        return bounded(evaluatedDimension(value, parent, content, maximum, width, height, sibling, fallback));
    }

    private static float evaluatedDimension(final JsonElement value, final float parent, final float content, final float maximum,
                                         final float width, final float height, final float sibling, final float fallback) {
        return NativeUiDimension.parse(value).resolve(parent, content, maximum, width, height, sibling, fallback);
    }

    private float offset(final UiScene.Node node, final int axis, final float parent, final Size size) {
        final var dimension = this.dimensionValue(node, "offset", axis);
        return dimension == null ? 0 : dimension.resolve(parent, 0, 0, size.width, size.height, 0, 0);
    }

    /**
     * Native solves a control's position like its size (binder 0x1405196c0, solver 0x14051a6d0): the parent
     * anchor point, less the control's own anchor point, plus the authored offset, clamped to the native range.
     */
    private static float position(final float value) {
        return value > MAXIMUM_VALUE ? MAXIMUM_VALUE : Math.max(value, MINIMUM_VALUE);
    }

    private boolean contentDimension(final UiScene.Node node, final int axis) {
        final var size = this.dimensionValue(node, "size", axis);
        return size != null && (size.uses(NativeUiDimension.Unit.CHILDREN) || size.uses(NativeUiDimension.Unit.MAX_CHILD));
    }

    public static float vector(final UiScene.Node node, final String key, final int axis, final float fallback) {
        final JsonElement value = node.get(key);
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() <= axis) return fallback;
        final float result = value.getAsJsonArray().get(axis).getAsFloat();
        if (!Float.isFinite(result) || Math.abs(result) > LIMIT) throw new IllegalArgumentException("Invalid native UI vector");
        return result;
    }

    private static float bounded(final float value) {
        if (!Float.isFinite(value) || Math.abs(value) > LIMIT) throw new IllegalArgumentException("Native UI dimension exceeds layout limits");
        return Math.max(0, value);
    }

    private Grid grid(final UiScene.Node node, final float width, final float height) {
        if (!node.type().equals("grid")) return new Grid(1, 1, true, false, false, false);
        final boolean horizontal = !node.string("grid_fill_direction", "horizontal").equals("vertical");
        final var window = this.windows.get(node);
        final int count = window == null ? node.children().size() : window.size();
        if (count > 8192) throw new IllegalArgumentException("Native grid exceeds child limits");
        final boolean explicit = node.has("grid_dimensions");
        final String rescaling = node.string("grid_rescaling_type", "none");
        final boolean manual = node.string("grid_item_template", "").isEmpty();
        int columns = gridCapacity(node, 0, manual);
        int rows = gridCapacity(node, 1, manual);
        if (manual && (columns == 0 || rows == 0))
            throw new IllegalArgumentException("Unsupported zero-capacity manual native grid");
        final boolean rescaled = !explicit && !manual && (rescaling.equals("horizontal") || rescaling.equals("vertical"));
        if (manual) {
            for (final var child : node.children()) {
                final int[] position = gridPosition(child);
                try {
                    Math.addExact(Math.multiplyExact(columns, position[1]), position[0]);
                } catch (final ArithmeticException error) {
                    throw new IllegalArgumentException("Native grid index exceeds its range", error);
                }
            }
        }
        if (rescaled) {
            float cellWidth = 0, cellHeight = 0;
            for (final var child : node.children()) {
                final Size size = this.measure(child, width, height);
                cellWidth = Math.max(cellWidth, size.width);
                cellHeight = Math.max(cellHeight, size.height);
            }
            // Percentage sizing can round an exact capacity down by one float ULP.
            if (rescaling.equals("horizontal")) {
                columns = cellWidth > 0 ? Math.clamp((int) Math.floor(Math.nextUp(width / cellWidth)), 1, 128) : 1;
                rows = Math.max(1, (int) Math.ceilDiv((long) count, columns));
            } else {
                rows = cellHeight > 0 ? Math.clamp((int) Math.floor(Math.nextUp(height / cellHeight)), 1, 4096) : 1;
                columns = Math.max(1, (int) Math.ceilDiv((long) count, rows));
            }
        }
        if (!manual) {
            if (horizontal) rows = Math.max(rows, (int) Math.ceilDiv((long) count, columns));
            else columns = Math.max(columns, (int) Math.ceilDiv((long) count, rows));
        }
        return new Grid(columns, rows, horizontal, rescaled, manual, window != null);
    }

    private static int gridCapacity(final UiScene.Node node, final int axis, final boolean manual) {
        final JsonElement value = node.get("grid_dimensions");
        if (value == null) return manual ? 0 : 1;
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 2)
            throw new IllegalArgumentException("Invalid native grid capacity");
        final JsonElement count = value.getAsJsonArray().get(axis);
        if (!count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Invalid native grid capacity");
        try {
            final int capacity = count.getAsBigDecimal().intValueExact();
            if (capacity < 0) throw new IllegalArgumentException("Invalid native grid capacity");
            return manual ? capacity : Math.max(1, capacity);
        } catch (final ArithmeticException error) {
            throw new IllegalArgumentException("Invalid native grid capacity", error);
        }
    }

    private static int[] gridPosition(final UiScene.Node node) {
        final JsonElement value = node.get("grid_position");
        if (value == null) return new int[]{0, 0};
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 2)
            throw new IllegalArgumentException("Invalid native grid position");
        final int[] position = new int[2];
        for (int axis = 0; axis < position.length; axis++) {
            final JsonElement coordinate = value.getAsJsonArray().get(axis);
            if (!coordinate.isJsonPrimitive() || !coordinate.getAsJsonPrimitive().isNumber())
                throw new IllegalArgumentException("Invalid native grid position");
            try {
                position[axis] = coordinate.getAsBigDecimal().intValueExact();
            } catch (final ArithmeticException error) {
                throw new IllegalArgumentException("Invalid native grid position", error);
            }
            if (position[axis] < 0) throw new IllegalArgumentException("Invalid native grid position");
        }
        return position;
    }

    private record Grid(int columns, int rows, boolean horizontal, boolean rescaled, boolean manual, boolean windowed) {
        int[] position(final UiScene.Node node, final int index) {
            if (this.manual) return gridPosition(node);
            final int original = this.windowed ? node.get("collection_index").getAsInt() : index;
            return this.horizontal ? new int[]{original % this.columns, original / this.columns}
                : new int[]{original / this.rows, original % this.rows};
        }
    }

    /**
     * An unrecognized name keeps the control's default anchor. Native places a panel anchored as "middle_left"
     * (Mystrick Games' scoreboard) centered on both axes, the same as an unanchored panel.
     */
    private static float[] anchor(final String name, final String fallback) {
        return switch (name) {
            case "top_left" -> new float[]{0, 0};
            case "top_middle" -> new float[]{.5F, 0};
            case "top_right" -> new float[]{1, 0};
            case "left_middle" -> new float[]{0, .5F};
            case "center" -> new float[]{.5F, .5F};
            case "right_middle" -> new float[]{1, .5F};
            case "bottom_left" -> new float[]{0, 1};
            case "bottom_middle" -> new float[]{.5F, 1};
            case "bottom_right" -> new float[]{1, 1};
            default -> anchor(fallback, "center");
        };
    }

    public interface Metrics {
        Size intrinsic(UiScene.Node node);

        default Size constrained(final UiScene.Node node, final float width) {
            return this.intrinsic(node);
        }
    }

    /** A pinned size (not NaN) replaces the computed one, as an inherited maximum sibling size does natively. */
    private record Measurement(float width, float height, float siblingWidth, float siblingHeight, float defaultWidth,
                               float defaultHeight, float pinnedWidth, float pinnedHeight) {
        Measurement(final float width, final float height, final float siblingWidth, final float siblingHeight,
                    final float defaultWidth, final float defaultHeight) {
            this(width, height, siblingWidth, siblingHeight, defaultWidth, defaultHeight, UNSOLVED, UNSOLVED);
        }
    }

    private static Size stored(final Size size) {
        return Float.isNaN(size.width) || Float.isNaN(size.height) ? new Size(stored(size.width), stored(size.height)) : size;
    }

    private static float stored(final float value) {
        return Float.isNaN(value) ? 0 : value;
    }

    public record Size(float width, float height) {}
    public record Box(UiScene.Node node, Rect bounds, Rect clip, Size content, Rect scrollViewport, float layer, List<Box> children) {
        public Rect visibleBounds() {
            return this.bounds.intersect(this.clip);
        }
    }

    public record Rect(float x, float y, float width, float height) {
        public Rect intersect(final Rect other) {
            final float left = Math.max(this.x, other.x), top = Math.max(this.y, other.y);
            return new Rect(left, top, Math.max(0, Math.min(this.x + this.width, other.x + other.width) - left),
                Math.max(0, Math.min(this.y + this.height, other.y + other.height) - top));
        }

        public boolean contains(final double x, final double y) {
            return x >= this.x && y >= this.y && x < this.x + this.width && y < this.y + this.height;
        }
    }
}
