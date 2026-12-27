<!-- full-pr-body -->
A broken geometry file could hide a working model from a lower pack, even when the error was in another definition. This checks modern files before a path or identifier wins. The pack reader reports the bad field and continues. Direct model editing still supports shorthand input.

I loaded two packs together in Bedrock 1.26.70.3 and compared the selected models with CubeConverter. All 192 selections agreed after the fix, up from 102. I used separate sibling models to tell a rejected file from a valid model that draws nothing.

A four-color texture checked the orientation of mirrored faces and negative UV sizes. The exported Java faces matched all 170 visible cases. The client and reader rejected the other 22. The browser viewer also matched 232 visible coordinate and rotation checks. All 249 built-in geometries still load.

Six armor stands showed that slot binding starts at 1.16.0. The browser fixture now uses that version and keeps its right-hand assertion.

I compared the [geometry schemas](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.21.0?view=minecraft-bedrock-stable) and [shelf version change](https://learn.microsoft.com/en-us/minecraft/creator/documents/update1.26.40?view=minecraft-bedrock-stable) with REA traces of identifier validation and field conversion. The regression tests passed on both JSON backends, along with the Gradle suite, API compatibility check and browser tests.

Created with GPT-6.3-Astra in Codex.
