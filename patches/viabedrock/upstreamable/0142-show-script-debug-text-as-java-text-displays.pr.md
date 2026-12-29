## Purpose

Servers that draw holograms with the `@minecraft/debug-utilities` script module send `PrimitiveShapesPacket` (328). ViaBedrock dropped the packet, so the text never appeared on Java. One public server draws its whole spawn hologram this way: a welcome message, a Discord link and live player counts per game mode.

## Change

Text shapes become Java text displays. The other shape types become native line lists on `viabedrock:primitive_shapes_v1`. Core sends them only to a client that registers that channel; otherwise they stay hidden.

The text display copies native 1.26.60 behavior:

- **Position:** the text block's center sits half a line below the shape location.
- **Color:** the shape color applies to unformatted text and to text after `§r`.
- **Background:** a dark plate is drawn unless the script overrides it.
- **Depth:** text stays visible through blocks, even with `depthTest` set.
- **Rotation:** with `useRotation`, the text faces north at zero rotation. Each axis turns it right-handed, and the angles arrive in degrees.

Attached shapes follow their entity. Shapes with a lifetime expire on their own. Dimension 3 means the script gave no dimension, so the shape shows in every dimension.

Line geometry follows the native 1.26.60.5 builders, established with REA and listed in the commit body:

- **Lines and arrows** ignore scale. An arrow draws a head ring before the tip, spokes to the tip and ring center, and the shaft.
- **Boxes** are centered on the location. **Circles** are horizontal rings, and **spheres** add rings around Z and X.
- **Cylinders, pyramids, ellipsoids and cones** draw wireframes only. The fill path exists, but the packet never enables it.
- **Rotation** is in degrees around the location: Z first, then Y, then X.
- **Lines** are one pixel wide, depth tested and opaque.

## Validation
- On Bedrock 1.26.70.3 and Java 26.4.1, two eight-stage fixtures checked line visibility, color, endpoint changes, dimension changes and repeated IDs. The Java client previously kept removed lines in three stages. Both clients now agree on the visible lines in all 16 stages. The clients used different fields of view.

- `PrimitiveShapeGeometryTest` compares every shape type with the output of its native builder, run under emulation with the same inputs.
- `PrimitiveShapeTrackerTest` parses four entries that BDS sent to the native client: a removal, a text, a box and an arrow. It also parses a captured 3 by 1 cylinder. It checks the parsed box bound and arrow head fields, the line message round trip, the anchor offset, the colors, the see-through flag and the yaw direction.
- I compared native Bedrock 1.26.60 with the patched Java client on a BDS 1.26.66 world that has the Beta APIs experiment. Both drew the same scene: one-line and multi-line text, scale 2, a red shape color with `§a` and `§r` codes, the default and a transparent background, text behind a wall, and single-axis yaw, pitch and roll.
- That server draws each hologram line twice: a dark copy, then a white copy about 0.04 blocks away. I recreated that pair on the probe world. Native and Java both kept the white copy on top, whether viewed from the north or the south.
- The public server's spawn hologram now appears on Java.
- A top-down pair on the same world compared an arrow with head length 2 and radius 0.5, and a cylinder with radii 3 by 1, height 2 and 16 segments. Native drew a 2-block head over a 4-point diamond and a 6 by 2 block ellipse with side lines at the axes. Java now matches both.

## Limits

- Only arrows and cylinders were compared on screen. The other line shapes come from emulating the native builders.

- Native hides the text when the HUD is hidden. Java text displays stay visible.
- Native was compared only for single-axis rotations. Combined angles assume the order yaw, then pitch, then roll.
- Line gap height and the backface options have no Java text display equivalent and are ignored.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0142-show-script-debug-text-as-java-text-displays.patch#L6-L83)
