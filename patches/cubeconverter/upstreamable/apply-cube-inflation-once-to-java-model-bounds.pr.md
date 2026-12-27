<!-- full-pr-body -->
Reading the bounds of an exported cube applied its inflation again. In the regression, a minimum X of -0.5 became -1. Negative overrides also shrank the reported box twice.

Clear the pending amount after expanding the Java copy. Both the single-item and separate-item paths now report the baked coordinates, and the original Bedrock geometry retains its authored values.

I traced [query.bone_aabb](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/queryfunctions/query_bone_aabb?view=minecraft-bedrock-stable) with REA and compared all six coordinates of 24 boxes with the 1.26.70.3 client. All 144 comparisons and both control groups matched. The test failed on both JSON backends before the fix. Both now pass, along with the API comparison and standalone build.

Created with GPT-6.3-Astra in Codex.
