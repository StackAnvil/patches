# Read the held item scale from client entities

The vanilla sulfur cube sets `held_item_scale` to 2.678. Expose that factor through `BedrockEntityOptions.heldItemScale()` and retain the previous constructor. Missing or invalid factors use 1.0, following the [Creator scale contract](https://learn.microsoft.com/en-us/minecraft/creator/documents/update1.26.10?view=minecraft-bedrock-stable). REA confirmed the field in the 1.26.70.3 actor loader.

`EntityOptionsTest` covers the sulfur cube value, omission, null and nonpositive factors. Rendering the held item remains the consumer’s responsibility. I also parsed the shipped Bedrock 1.26.70.3 sulfur cube definition and recovered 2.678.

Both the standard and ViaVersion Gson suites passed independently on the upstream base.

Created with GPT-6.3 Astra in Codex.
