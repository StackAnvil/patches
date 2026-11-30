# feat(render): draw native script debug shapes

## Purpose

Draw the script debug lines, boxes, spheres, circles, arrows, cylinders, pyramids, ellipsoids and cones that ViaBedrock sends as native line lists.

## Design constraints

Native 1.26.60.5 draws these shapes as one depth-tested line list with a material that has no blending. The add-on draws each line as a one-pixel Java gizmo line with full alpha and the normal depth test. Core owns the geometry, lifetimes and dimension changes; the add-on only places the lines, follows attached entities and applies the maximum render distance.

Prerequisites:

- viabedrock/0142-show-script-debug-text-as-java-text-displays.patch: Publish the primitive shape line message and its channel.

## Validation and remaining limits

`BedrockPrimitiveShapesTest` covers replacement, removal and clearing by id, attached shapes without an entity, the render distance cutoff and opaque colors.

Native and Java were not compared on screen. Whether native hides line shapes with the HUD was not checked; Java gizmos stay visible.
