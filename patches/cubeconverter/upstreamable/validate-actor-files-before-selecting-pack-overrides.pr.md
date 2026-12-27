<!-- full-pr-body -->
A malformed higher-priority actor could replace a valid one before decoding failed. Check each versioned file before selection, report its path where possible and keep the lower candidate. Inherited initialize and pre-animation scripts retain the case rules of their source file.

The [actor schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/actor_resource_definition.v1.26.0?view=minecraft-bedrock-stable), REA field registrations and in-game probes on Bedrock 1.26.70.3 agree on the shape of the script lists and public declarations. I also checked legacy controller groups, field types, nulls and the 1.18.20 string-case boundary in the client.

Mojang's [flattened samples](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3/resource_pack/entity) combine legacy controllers with modern roots on seven entities. Accept those files and run only the modern roots, matching the shipped pack layers. The client rejects this combination in an individual custom pack. The direct parser keeps its scalar script extension. Hosts still compile the Molang expressions.

Both JSON builds and the API check passed. The combined stack loaded and ran all 222 selected actors from 58 shipped layers and all 188 from the samples. The standalone build and all 29 viewer tests passed.

Created with GPT-6.3-Astra in Codex.
