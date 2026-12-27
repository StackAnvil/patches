<!-- full-pr-body -->
A bone with only a west face reported both sides of the cube. An empty UV map still extended the box, and a cube's own rotation had no effect. Negative sizes and large deflations could also swap a minimum and a maximum.

Use the corners of defined faces in [query.bone_aabb](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/queryfunctions/query_bone_aabb?view=minecraft-bedrock-stable). Keep the pivot in the result and apply cube rotation before the bone's pose. The editor still measures whole, unrotated cubes.

I traced the native query and its quad walk with REA. All 960 in-game comparisons and controls matched the viewer on Bedrock 1.26.70.3, including mirrored faces, implicit pivots and mixed rotations. The regressions failed on both JSON backends before the fix. Both now pass, along with the API comparison and standalone build.

Created with GPT-6.3-Astra in Codex.
