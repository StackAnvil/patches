<!-- full-pr-body -->
Changing the held item could leave it at the wrong size. Preserve the holder's scale expression and evaluate it each frame after pre-animation. The float constructor and getter remain available. Hosts with a Molang context can call `heldItemScale(engine)`.

The viewer scales the main hand only. A nonzero `hide_held_items` hides both hands and leaves head equipment alone. Disabling attachments still allows ordinary held items to render.

I checked the REA actor field registration and [Bedrock 26.30 update notes](https://learn.microsoft.com/en-us/minecraft/creator/documents/update1.26.30?view=minecraft-bedrock-stable). In the 1.26.70.3 client, six armor stands held blocks in both hands. The main hand followed factors of 2, 1 and 0.5. Zero and negative factors gave normal size. Swapping the block changed the expression result without affecting the off hand. Separate helmet checks confirmed the visibility rules.

The browser test failed on the original viewer and now passes. Both JSON builds, API compatibility, the standalone build and all 29 viewer tests passed.

Created with GPT-6.3-Astra in Codex.
