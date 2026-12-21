<!-- full-pr-body -->
Asymmetric box textures kept the wrong side strip on mirrored cubes. Java export now swaps the east and west strips after box expansion reverses U. Hidden legacy bones retain their transforms for visible children and contribute no cubes to fitting or export.

The [geometry reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable) describes the side swap. The [legacy schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.8.0?view=minecraft-bedrock-stable) lists `neverRender`. REA confirmed both keys in the Bedrock 1.26.70.3 geometry code.

Both Gson builds passed tests for single and multi-item export. Across 848 CubeCraft models, the exported east strip matched the original west strip on 0 of 340 mirrored box cubes before the fix and all 340 with the combined changes.

I replayed a recorded CubeCraft scene in the Java client with both Java and Bedrock feel using the combined patches. The asymmetric box and hidden bone cases are covered by fixtures. The replay did not isolate their visual effects.

Created with GPT-6.3 Astra in Codex.
