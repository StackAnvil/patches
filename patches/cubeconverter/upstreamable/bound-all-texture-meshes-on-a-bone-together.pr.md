<!-- full-pr-body -->
Texture mesh expansion could exceed the caller’s limit by restarting it for every sprite. Missing sprites bypassed it completely. The viewer also colored the voxels with the mask texture, so changing the actor’s render layer did nothing.

Share one allowance per bone and skip hidden geometry. The new `layerCubes` path uses only resolved masks and leaves voxel faces available for the render controller. Standalone exports keep their named faces and cutout fallbacks. Switching back to the controller releases a manual texture override.

I compared [texture meshes](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.21.0?view=minecraft-bedrock-stable) with Bedrock 1.26.70.3 using separate mask and color textures. Mixed-case aliases worked, undeclared aliases and raw paths drew nothing, and opaque layers extruded alpha 2 but skipped 1. The projected dimensions of 192 rectangular, scaled and partially masked examples agreed within two screen pixels. The output limit itself is a caller setting.

Both JSON backends, the API comparison, the standalone build and all 36 standalone browser tests passed.

Created with GPT-6.3-Astra in Codex.
