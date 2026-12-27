<!-- full-pr-body -->
A pack could name a custom caustics texture or turn off shadows and the decoded environment lost those settings. CubeConverter also read temperature from packs that predate it.

Read each file's format version before decoding its water and color grading fields. The existing Java constructors still work. Record patterns that deconstruct `Water`, `Waves`, `Caustics` or `Grade` need the new components.

I checked the schemas in the 1.26.70.3 client against the [1.21.40 and 1.21.80 water formats](https://github.com/MicrosoftDocs/minecraft-creator/blob/376d9cc99958b5da1d53e0b81365e52910f5f922/creator/Documents/DeferredLighting/WaterCustomization.md), the [1.21.120 change](https://www.minecraft.net/en-us/article/minecraft--bedrock-edition-1-21-120) and the [water](https://learn.microsoft.com/en-us/minecraft/creator/documents/vibrantvisuals/watercustomization?view=minecraft-bedrock-stable) and [color grading](https://learn.microsoft.com/en-us/minecraft/creator/documents/vibrantvisuals/colorgradingtonemappingcustomization?view=minecraft-bedrock-stable) guides.

Both JSON builds failed the two new tests before the decoder changes. Both now pass, and the API check passed. The pack index loaded all 50 environment definitions from [Mojang's matching sample pack](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3/resource_pack). This verifies authored values. I didn't measure Vibrant Visuals output.

Created with GPT-6.3-Astra in Codex.
