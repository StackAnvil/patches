<!-- full-pr-body -->
A black grayscale image stayed opaque in the viewer because browsers expand it to RGB. Track the source channel count for PNG, JPEG and TGA. Use one-channel intensity as opacity for Bedrock materials, sprite previews and texture mesh masks. Preserve the opacity of RGB palettes, transparency keys and Java model imports.

[Canvas conversion](https://developer.mozilla.org/en-US/docs/Web/API/CanvasRenderingContext2D/putImageData) also erased RGB at alpha zero. An opaque entity turned black even when the TGA stored bright red. Keep the original pixels when transparent texels carry color. If the device limit is smaller, resample by nearest neighbor before upload. The browser test checks both the rendered color and a 4096×1 allocation on a simulated 4096-pixel device.

The emitter preview drew a solid rectangle over sprite textures, sometimes before they finished loading. Draw the cropped sprite when ready, even while paused. Use the same decoded [particle tints](https://mojang.github.io/bedrock-samples/Particles.html) in the Java API and browser. For `particles_blend`, use `#FFRRGGBB` or a numeric RGB array for an opaque tint. Bedrock 1.26.70.3 reads `#RRGGBB` with zero alpha in both direct and gradient colors. I tested effect formats 1.10.0 and 1.26.70. `particles_alpha` tests just the texture at 128 and keeps the tint's RGB. `particles_blend` uses both alpha values. A gradient stop with a MoLang expression keeps its place with a neutral white tint. Motion and gradients are still approximate.

I compared one-channel images with gray-plus-alpha, RGB and RGBA controls in Bedrock 1.26.70.3 and checked the decoder paths from [#143](https://github.com/AlexProgrammerDE/CubeConverter/pull/143). The client matched the intensity-as-alpha control for particles and entities. Native grayscale mesh silhouettes varied, so the mesh preview uses the same deterministic opacity as the material.

Both JSON builds and the API check passed. Across 384 in-game particle samples, 374 RGB values matched exactly and the rest differed by at most one per channel. The browser tests cover visibility, voxel counts, TGA orientation and colors, sprite cropping and blend versus cutout opacity.

Created with GPT-6.3-Astra in Codex.
