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
package net.pistonmaster.stackanvil.camera;

import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting.Candidate;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import net.pistonmaster.stackanvil.camera.CameraRaycast.Box;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Native block discovery, two-slice cache and visible-face queries. World geometry and policies are caller-owned. */
public final class CameraAimAssistBlocks {

    private static final List<Vector> NORMALS = List.of(new Vector(0, -1, 0), new Vector(0, 1, 0),
            new Vector(0, 0, -1), new Vector(0, 0, 1), new Vector(-1, 0, 0), new Vector(1, 0, 0));
    private final Cache cache = new Cache();

    /** Clear retains allocation between slices; removal of the native component resets its bucket count too. */
    public void reset() {
        this.cache.clear();
        this.cache.buckets = new Entry[8];
    }

    /**
     * The caller refreshes its cached frustum on odd ticks only. Odd captures clear the previous targets;
     * even captures append the lower half. Both halves retain the first observation of each block position.
     */
    public void capture(final int tick, final CameraAimAssistFrustum frustum, final boolean liquids, final World world) {
        if ((tick & 1) != 0) {
            this.cache.clear();
        }
        for (final Vector end : rays(frustum, (tick & 1) == 0)) {
            final Hit hit = cast(frustum.origin(), end, (int) frustum.distance(), false, liquids, world);
            if (hit != null && !hit.excluded) {
                this.cache.add(hit);
            }
        }
    }

    /** Native final selection calls this on even ticks, after the second discovery slice. */
    public List<Target> visibleTargets(final Vector eye, final float distance, final boolean liquids, final World world) {
        final List<Target> targets = new ArrayList<>();
        for (final Hit hit : this.cache.targets()) {
            final List<Point> points = visiblePoints(hit, eye, distance, liquids, world);
            if (!points.isEmpty()) {
                targets.add(new Target(hit, points, CameraAimAssistTargeting.priorityScale(hit.priority)));
            }
        }
        return List.copyOf(targets);
    }

    public List<Hit> capturedTargets() {
        return this.cache.targets();
    }

    /** Native uses ceil(vertical) rows and twice ceil(horizontal) columns per slice, with one-block spacing. */
    public static List<Vector> rays(final CameraAimAssistFrustum frustum, final boolean lowerHalf) {
        final float horizontal = frustum.horizontalExtent();
        final float vertical = frustum.verticalExtent();
        if (!Float.isFinite(horizontal) || !Float.isFinite(vertical) || horizontal < 0 || vertical < 0
                || horizontal > 16 || vertical > 16) {
            throw new IllegalArgumentException("Invalid aim-assist grid extents");
        }
        final int rows = (int) Math.ceil(vertical);
        final int columns = 2 * (int) Math.ceil(horizontal);
        final Vector right = frustum.right();
        final Vector up = frustum.up();
        float x = right.x() * horizontal + frustum.farCenter().x() + up.x() * vertical;
        float y = right.y() * horizontal + frustum.farCenter().y() + up.y() * vertical;
        float z = right.z() * horizontal + frustum.farCenter().z() + up.z() * vertical;
        if (lowerHalf) {
            x -= up.x() * rows;
            y -= up.y() * rows;
            z -= up.z() * rows;
        }
        final List<Vector> rays = new ArrayList<>(rows * columns);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                rays.add(new Vector((x - right.x() * column) - up.x() * row,
                        (y - right.y() * column) - up.y() * row, (z - right.z() * column) - up.z() * row));
            }
        }
        return List.copyOf(rays);
    }

    /** Face points remain in Bedrock down/up/north/south/west/east order. Excluded obstructions still block visibility. */
    public static List<Point> visiblePoints(final Hit hit, final Vector eye, final float distance,
                                           final boolean liquids, final World world) {
        final Box box = hit.bounds;
        final float hx = (box.maxX() - box.minX()) * .5F;
        final float hy = (box.maxY() - box.minY()) * .5F;
        final float hz = (box.maxZ() - box.minZ()) * .5F;
        final float cx = box.minX() + hx;
        final float cy = box.minY() + hy;
        final float cz = box.minZ() + hz;
        final List<Point> points = new ArrayList<>(3);
        for (int face = 0; face < NORMALS.size(); face++) {
            final Vector normal = NORMALS.get(face);
            final Vector point = new Vector(hx * normal.x() + cx, hy * normal.y() + cy, hz * normal.z() + cz);
            if ((eye.z() - point.z()) * normal.z()
                    + ((eye.y() - point.y()) * normal.y() + (eye.x() - point.x()) * normal.x()) > 0) {
                final Vector start = new Vector(point.x() - normal.x() * .001F,
                        point.y() - normal.y() * .001F, point.z() - normal.z() * .001F);
                if (!world.obstructed(start, eye, (int) distance, liquids) && points.size() < 3) {
                    points.add(new Point(face, point));
                }
            }
        }
        return List.copyOf(points);
    }

    /**
     * Maximum steps counts DDA transitions, not Euclidean distance. The starting cell always uses the base layer
     * and skips a box enclosing the start. Later cells prefer accepted extra blocks when liquids are enabled.
     * Discovery intersects whole grid cells; obstruction intersects their native selection boxes.
     */
    public static Hit cast(final Vector start, final Vector end, final int maximumSteps, final boolean exactBounds,
                           final boolean liquids, final World world) {
        if (maximumSteps < 0 || maximumSteps > 16) {
            throw new IllegalArgumentException("Invalid aim-assist ray step limit");
        }
        if (nan(start) || nan(end)) {
            return null;
        }
        int x = floor(start.x());
        int y = floor(start.y());
        int z = floor(start.z());
        final int endX = floor(end.x());
        final int endY = floor(end.y());
        final int endZ = floor(end.z());
        final Block initial = world.base(x, y, z);
        if (accepted(initial, liquids) && nonempty(initial.bounds) && !contains(initial.bounds, start)) {
            final Surface surface = intersect(initial.bounds, start, end);
            if (surface != null) {
                final Vector point = surface.position;
                return new Hit(new Cell(floor(point.x()), floor(point.y()), floor(point.z())), initial.bounds,
                        surface.face, initial.priority, false, false, initial.excluded);
            }
        }
        float px = start.x();
        float py = start.y();
        float pz = start.z();
        for (int step = 0; step < maximumSteps; step++) {
            if (Float.isNaN(px) || Float.isNaN(py) || Float.isNaN(pz) || x == endX && y == endY && z == endZ) {
                return null;
            }
            final float bx = x < endX ? (float) (x + 1) : x > endX ? x : 0;
            final float by = y < endY ? (float) (y + 1) : y > endY ? y : 0;
            final float bz = z < endZ ? (float) (z + 1) : z > endZ ? z : 0;
            final float dx = end.x() - px;
            final float dy = end.y() - py;
            final float dz = end.z() - pz;
            final float tx = x == endX ? 999 : (bx - px) / dx;
            final float ty = y == endY ? 999 : (by - py) / dy;
            final float tz = z == endZ ? 999 : (bz - pz) / dz;
            if (ty > tx && tz > tx) {
                x += x < endX ? 1 : -1;
                px = bx;
                py += dy * tx;
                pz += dz * tx;
            } else if (ty < tz) {
                y += y < endY ? 1 : -1;
                px += dx * ty;
                py = by;
                pz += dz * ty;
            } else {
                z += z < endZ ? 1 : -1;
                px += dx * tz;
                py += dy * tz;
                pz = bz;
            }
            Block block = liquids ? world.extra(x, y, z) : null;
            final boolean extra = accepted(block, liquids);
            if (!extra) {
                block = world.base(x, y, z);
            }
            if (!accepted(block, liquids)) {
                continue;
            }
            final Box bounds = exactBounds ? block.bounds : cellBounds(x, y, z);
            final Surface surface = intersect(bounds, start, end);
            if (surface != null) {
                return new Hit(new Cell(x, y, z), block.bounds, surface.face, block.priority,
                        extra || block.liquid, !extra && block.liquid && block.liquidDepth != 0, block.excluded);
            }
        }
        return null;
    }

    /**
     * Native aim intersections use world-space float math. CameraRaycast.Box instead subtracts the block cell
     * before intersecting camera collision shapes; reusing that method changes large-coordinate results.
     */
    public static Surface intersect(final Box box, final Vector start, final Vector end) {
        if (!nonempty(box)) {
            return null;
        }
        final float dx = end.x() - start.x();
        final float dy = end.y() - start.y();
        final float dz = end.z() - start.z();
        float closest = Float.POSITIVE_INFINITY;
        Surface selected = null;
        for (int plane = 0; plane < 6; plane++) {
            final int axis = plane / 2;
            final float delta = axis == 0 ? dx : axis == 1 ? dy : dz;
            if (delta * delta < 1E-7F) {
                continue;
            }
            final boolean upper = (plane & 1) != 0;
            final float boundary = switch (axis) {
                case 0 -> upper ? box.maxX() : box.minX();
                case 1 -> upper ? box.maxY() : box.minY();
                default -> upper ? box.maxZ() : box.minZ();
            };
            final float origin = axis == 0 ? start.x() : axis == 1 ? start.y() : start.z();
            final float fraction = (boundary - origin) / delta;
            if (!(fraction >= 0 && fraction <= 1)) {
                continue;
            }
            final float x = fraction * dx + start.x();
            final float y = fraction * dy + start.y();
            final float z = fraction * dz + start.z();
            if (axis != 0 && !(x >= box.minX() && x <= box.maxX()) || axis != 1 && !(y >= box.minY() && y <= box.maxY())
                    || axis != 2 && !(z >= box.minZ() && z <= box.maxZ())) {
                continue;
            }
            final float sx = x - start.x();
            final float sy = y - start.y();
            final float sz = z - start.z();
            final float distance = sz * sz + (sy * sy + sx * sx);
            if (selected == null || distance < closest) {
                closest = distance;
                final int face = switch (axis) {
                    case 0 -> 4 + (plane & 1);
                    case 1 -> plane & 1;
                    default -> 2 + (plane & 1);
                };
                selected = new Surface(new Vector(x, y, z), face);
            }
        }
        return selected;
    }

    private static boolean accepted(final Block block, final boolean liquids) {
        return block != null && (liquids || !block.liquid);
    }

    private static Box cellBounds(final int x, final int y, final int z) {
        final float hx = x + 1;
        final float hy = y + 1;
        final float hz = z + 1;
        return new Box(Math.min(x, hx), Math.min(y, hy), Math.min(z, hz), Math.max(x, hx), Math.max(y, hy), Math.max(z, hz));
    }

    private static boolean nonempty(final Box box) {
        return box.minX() < box.maxX() && box.minY() < box.maxY() && box.minZ() < box.maxZ();
    }

    private static boolean contains(final Box box, final Vector point) {
        return point.x() >= box.minX() && point.x() <= box.maxX() && point.y() >= box.minY() && point.y() <= box.maxY()
                && point.z() >= box.minZ() && point.z() <= box.maxZ();
    }

    private static boolean nan(final Vector point) {
        return Float.isNaN(point.x()) || Float.isNaN(point.y()) || Float.isNaN(point.z());
    }

    private static int floor(final float value) {
        // CVTTSS2SI returns INT_MIN for out-of-range native coordinates.
        return value < Integer.MIN_VALUE || value >= 2147483648F ? Integer.MIN_VALUE : (int) Math.floor(value);
    }

    private static long hash(final Cell cell) {
        long hash = coordinateHash(cell.x) + 0x9E3779B9L;
        hash ^= coordinateHash(cell.y) + 0x9E3779B9L + (hash >>> 2) + (hash << 6);
        return hash ^ (coordinateHash(cell.z) + 0x9E3779B9L + (hash >>> 2) + (hash << 6));
    }

    private static long coordinateHash(final int coordinate) {
        long hash = 0xCBF29CE484222325L;
        for (int shift = 0; shift < 32; shift += 8) {
            hash = (hash ^ (coordinate >>> shift & 255)) * 0x100000001B3L;
        }
        return hash;
    }

    public interface World {
        /** Returns null for air. Bounds must be the actual world-space native selection envelope, including known empty boxes. */
        Block base(int x, int y, int z);

        Block extra(int x, int y, int z);

        /** The shared exact-box query is also useful when filtering entity candidates. */
        default boolean obstructed(final Vector start, final Vector end, final int maximumSteps, final boolean liquids) {
            return cast(start, end, maximumSteps, true, liquids, this) != null;
        }
    }

    /** Priority and exclusion are resolved against the current native category before the query. */
    public record Block(Box bounds, boolean liquid, int priority, boolean excluded, int liquidDepth) {
        public Block {
            Objects.requireNonNull(bounds);
        }
    }

    public record Cell(int x, int y, int z) {
    }

    public record Hit(Cell cell, Box bounds, int face, int priority, boolean liquid, boolean nonzeroLiquidDepth, boolean excluded) {
    }

    public record Surface(Vector position, int face) {
    }

    public record Point(int face, Vector position) {
    }

    public record Target(Hit hit, List<Point> points, float scale) {
        public Target {
            points = List.copyOf(points);
            if (points.isEmpty() || points.size() > 3) {
                throw new IllegalArgumentException("Invalid aim-assist face count");
            }
        }

        public Candidate<Target> candidate() {
            return new Candidate<>(this, this.points.stream().map(Point::position).toList(), this.scale);
        }
    }

    /** Native unordered-map iteration is observable when scores tie. Clear retains the bucket allocation. */
    public static final class Cache {
        private final Map<Cell, Entry> entries = new HashMap<>();
        private Entry[] buckets = new Entry[8];
        private Entry first;
        private Entry last;

        public void clear() {
            this.entries.clear();
            Arrays.fill(this.buckets, null);
            this.first = this.last = null;
        }

        public boolean add(final Hit hit) {
            if (this.entries.containsKey(hit.cell)) {
                return false;
            }
            if (this.entries.size() + 1 > this.buckets.length) {
                int count = this.entries.size() + 1;
                if (this.buckets.length < 512) {
                    count = Math.max(count, this.buckets.length * 8);
                }
                this.rehash(Integer.highestOneBit(count - 1) << 1);
            }
            final Entry entry = new Entry(hit, hash(hit.cell));
            final int bucket = (int) entry.hash & this.buckets.length - 1;
            this.insertBefore(entry, this.buckets[bucket]);
            this.buckets[bucket] = entry;
            this.entries.put(hit.cell, entry);
            return true;
        }

        public int bucketCount() {
            return this.buckets.length;
        }

        public List<Hit> targets() {
            final List<Hit> hits = new ArrayList<>(this.entries.size());
            for (Entry entry = this.first; entry != null; entry = entry.next) {
                hits.add(entry.hit);
            }
            return List.copyOf(hits);
        }

        private void rehash(final int count) {
            this.buckets = new Entry[count];
            for (Entry entry = this.first; entry != null; ) {
                final Entry next = entry.next;
                final int bucket = (int) entry.hash & count - 1;
                final Entry before = this.buckets[bucket];
                if (before != null) {
                    if (entry.previous != null) {
                        entry.previous.next = entry.next;
                    } else {
                        this.first = entry.next;
                    }
                    if (entry.next != null) {
                        entry.next.previous = entry.previous;
                    } else {
                        this.last = entry.previous;
                    }
                    this.insertBefore(entry, before);
                }
                this.buckets[bucket] = entry;
                entry = next;
            }
        }

        private void insertBefore(final Entry entry, final Entry before) {
            final Entry previous = before == null ? this.last : before.previous;
            entry.previous = previous;
            entry.next = before;
            if (previous != null) {
                previous.next = entry;
            } else {
                this.first = entry;
            }
            if (before != null) {
                before.previous = entry;
            } else {
                this.last = entry;
            }
        }
    }

    private static final class Entry {
        private final Hit hit;
        private final long hash;
        private Entry previous;
        private Entry next;

        private Entry(final Hit hit, final long hash) {
            this.hit = hit;
            this.hash = hash;
        }
    }

}
