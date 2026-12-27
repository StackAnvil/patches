<!-- full-pr-body -->
A black grayscale image stayed opaque in the viewer because the browser expanded it to RGB. Track the source channel count when loading PNG, JPEG and TGA files. Sample one-channel intensity as opacity for Bedrock materials and use the same value to build a mesh mask. RGB palettes, transparency keys and Java model imports keep their original opacity.

I compared one-channel images with gray-plus-alpha, RGB and RGBA controls in Bedrock 1.26.70.3 and checked the decoder paths described in [#143](https://github.com/AlexProgrammerDE/CubeConverter/pull/143). The client matched the intensity-as-alpha control for particle and entity rendering. Native grayscale mesh silhouettes varied between fixtures, so this uses the same deterministic opacity as the material. The [PNG color types](https://www.w3.org/TR/png-3/#11IHDR) distinguish palette entries from a single gray channel.

The new browser test checks visibility for each encoding and the number of voxels produced by a black-and-white mask. The standalone build and all 36 browser tests passed.

Created with GPT-6.3-Astra in Codex.
