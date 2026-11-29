## Purpose

`FormatConverter.geometryToItemModel` shrinks geometry that leaves Java's -16 to 32 element range. It measured each cube from `from` to `to`, which assumes a positive size. A cube with a negative size has `from` above `to`, so the fitting code never measured its far corner.

Packs use a negative size with a negative inflate for inside-out overlay layers. One furniture model on a public server has such a layer reaching y 32.115. The model kept scale 1, and Java rejected it with "'from' specifier exceeds the allowed boundaries", so the item or block had no model.

## Change

Measure the smaller and larger corner on every axis. Geometry with positive sizes keeps the same scale.

## Validation

- `JavaItemModelTest.scalesAnInsideOutCubeThatReachesPastTheJavaLimit` fails before the change and passes after it.
- All 2813 geometries in that server's packs now convert inside Java's element range. Before the change, 3 did not.
