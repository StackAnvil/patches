# Report the direct owner of each cube

A cube inside the arm of a model reported the body as its owner. Store the enclosing bone name and leave hierarchy traversal on the bone itself, consistent with the [geometry structure](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.21.0?view=minecraft-bedrock-stable).

`GeometryInheritanceTest` checks both root and nested cube ownership after saving and reopening a model. A separate pass over 848 CubeCraft models found that all 20,809 cube links matched their enclosing bones.

Both the standard and ViaVersion Gson suites passed independently on the upstream base.

Created with GPT-6.3 Astra in Codex.
