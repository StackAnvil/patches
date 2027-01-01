## Death text and respawn controls

Preserve translated DeathInfo text before Java formatting conversion and send it to negotiated native-screen clients before the Java death packet.
The payload carries the actor lifetime and the plain Java projection. Visibility changes hide or restore both representations.
Clients without both channels, and source text outside the bounded transport, keep the Java path.

Original 1.26.60.5 formatter controls establish boundary spaces, palette-colored shadows and case-sensitive codes.
Packet tests cover source retention, ordering, visibility, capability gating and oversized-source fallback.

Installed software controls use an isolated screen candidate on direct and freshly rebuilt ViaProxy routes.
Both routes pass 25 stages covering packet order, visibility, capability changes, source updates with identical Java components, and usable fallback for oversized sources.
Declared searching/ready respawn responses at the loaded spawn verify retry cancellation across Java player replacement, followed by another death.
Complete journals retain the original bootstrap and all 26 declared Bedrock packets in order.

The [OreUI screen](0092-draw-the-bedrock-death-screen-as-the-native-oreui-route.patch) handles presentation separately. BDS respawn readiness, native activation timing, complete styled layout and native final pixels remain unverified.

## Suggested verification

Compare keyboard input and displayed text before and after the respawn controls become available.

## Local regression coverage

`BedrockDeathScreenKeysTest`, `BedrockDeathScreenMotionTest`, `BedrockDeathScreenTextTest`
