<!-- full-pr-body -->
A legacy skin could lose the entire base model when its identifier used `child:parent`. Resolve local parents in either order and accept a lookup for external legacy or modern documents. Preserve inherited atlas dimensions and cube defaults, support reset, and merge mesh faces in normalized UV space.

Preserve bounds, cape, render groups and explicit GUI framing when re-exporting Bedrock geometry. See the [legacy](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.8.0?view=minecraft-bedrock-stable) and [current geometry](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable) references. REA confirmed the bounds offset and render group keys in Bedrock 1.26.70.3.

Both Gson builds passed inheritance, mesh, cycle and metadata tests. Of the 847 CubeCraft models that declared a bounds offset, none retained it on export before the fix. All 847 retained it in the combined build.

I replayed a recorded CubeCraft scene in the Java client with both Java and Bedrock feel using the combined patches. The client evaluated models with authored bounds. The inheritance and GUI framing cases use fixtures. The previous ItemDisplayTransform constructor remains available, but record patterns must include the new component.

Created with GPT-6.3 Astra in Codex.
