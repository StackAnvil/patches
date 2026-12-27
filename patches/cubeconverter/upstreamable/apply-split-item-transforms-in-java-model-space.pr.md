<!-- full-pr-body -->
Separate items placed a rotated cube on the wrong side of the model. The element already used Java's reflected X axis. Its transform still used Bedrock pivots and a different rotation order.

Compose each part with the same pose as the single-item export, including the offset of a distant cube. Apply the transform to Java vertices relative to (8, 0, 8). Callers that corrected the signs themselves can remove that workaround.

Four cases failed on both JSON backends before the fix. I compared the exported vertices across 192 poses. All eight corners now agree with the single-item model in every pose, up from 37. In Bedrock 1.26.70.3, the projected outline of each model now matches the on-screen bounds within two pixels, up from 41 of 192. The fixtures cover mixed rotations, distinct parent and cube pivots, and unrotated controls. The Gradle and API checks, standalone build and all 38 browser tests on the stack passed.

Created with GPT-6.3-Astra in Codex.
