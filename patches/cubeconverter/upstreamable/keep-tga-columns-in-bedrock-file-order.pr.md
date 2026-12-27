<!-- full-pr-body -->
CubeConverter mirrored textures with the TGA right-origin bit and refused files with upper descriptor flags. Bedrock reads columns in file order. Only bit 5 changes the row order.

I checked the image probe and decoder in Bedrock 1.26.70.3 with REA. I also loaded raw, indexed and RLE textures on particle billboards in the native client. The old decoder disagreed with 36 of the 180 visible color samples. The isolated patch matched all 180. I excluded 12 low-alpha samples from that comparison.

The regression tests cover both vertical origins, palette alpha and upper descriptor flags. They failed before this change and passed on both JSON backends afterward. The Gradle suite, API compatibility check and isolated build passed.

Created with GPT-6.3-Astra in Codex.
