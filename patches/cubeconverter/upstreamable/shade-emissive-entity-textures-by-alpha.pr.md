<!-- full-pr-body -->
Transparent red disappeared from emissive models. Opaque samples on the same models stayed fully bright. The viewer now uses opacity to mix unlit and lit color and honors the cutouts selected by the material.

I compared the material definitions from Bedrock 1.26.70.3 with in-game panels. Transparent black vanished on emissive cutouts. Colored samples at alpha zero remained visible. Invisible endermen, spiders and phantoms kept alpha 1 through 254 and rejected both endpoints.

Across 168 samples, interpolation between the native unlit and lit references predicted each channel within one byte. The viewer retains its own scene lighting. Browser tests compare its lit, unlit and intermediate results and switch between custom and built-in materials on the same model. All 39 browser tests passed in the full stack.

Created with GPT-6.3-Astra in Codex.
