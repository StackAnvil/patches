## Suggested verification

Override an effect in a higher resource layer. Remove the layer and check that lookups return the original definition.

## Local regression coverage

`BedrockSoundBankTest`, `BedrockParticleDefinitionTest`, `BedrockServerResourcesTest`

The [Bedrock Audio library](https://github.com/StackAnvil/patches/tree/main/libs/bedrock-audio) tests FSB5 and SAOP decoding. The add-on compares the selected sounds with reference PCM when `STACKANVIL_SOUND_REFERENCE` is set.
