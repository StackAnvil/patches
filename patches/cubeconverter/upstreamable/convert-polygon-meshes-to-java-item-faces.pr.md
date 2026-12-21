# Export polygon surfaces as Java item elements

Java item elements cannot encode arbitrary triangles. Export rectangular quads with matching UV axes directly. Split other [polygons](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable) into triangles and approximate each with 2 to 32 two-sided strips. Sloped edges and arbitrary UVs are approximate. Java uses face normals instead of authored vertex normals.

The regression checks a rotated rectangle, UV orientation, a tapered triangle, a degenerate polygon and both export paths. REA confirmed the native mesh key lookup in 1.26.70.3. The strip conversion is a Java fallback.

Both the standard and vv-json suites passed on this branch with 89 tests each.

Created with GPT-6.3 Astra in Codex.
