## Suggested verification

Load a valid skin and then an oversized image. Confirm that decoding rejects the oversized image before texture allocation.

## Local regression coverage

`BedrockActorMaterialsTest`, `BedrockModelCubeTest`, `BedrockSkinImagesTest`
