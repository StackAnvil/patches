<!-- full-pr-body -->
Bedrock can reject an exported model even when CubeConverter reads it back successfully. The modern writer now keeps hidden parents and their attachment points without drawing their shapes, omits legacy flags, completes locator vectors and expands texture mesh shorthand.

I exported the same 192 fixtures before and after the change and loaded the files in Bedrock 1.26.70.3. The client showed 110 model markers before and all 192 after. The markers check whether each file loads. In a separate locator test, all 138 visible coordinate checks agreed with the browser viewer. The client hid 54 markers for malformed inputs.

I checked the [geometry schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.21.0?view=minecraft-bedrock-stable) and used REA to confirm how the reader handles missing coordinates and mesh depth. The regression tests cover both JSON backends, round trips and preservation of the source model. The Gradle suite, API compatibility check and browser tests passed.

Created with GPT-6.3-Astra in Codex.
