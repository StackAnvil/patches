# feat(sounds): play client-timed Bedrock ambient and heartbeat sounds

## Purpose

Play the native ambient, heartbeat, gallop, lava-step and ordinary step sounds for remote actors from their translated positions and ground state, instead of waiting for server sound events. The same change resolves the standing block with the native collision-shape rule.

## Design constraints

Client-timed actor sounds follow the native per-actor systems: step distance, climbing, scaffolding, water, flying, horse gallop, camel sand, lava and the amethyst chime. The translation keeps the sound requests in the actor tick and sends them through the level sound event translation. Local player steps stay on Java.

The standing block query asks for the tallest collision shape that crosses a flat box 0.2 below the actor's feet and uses the floored minimum corner of that shape. The shape table is generated from the Java 26.4.1 block-state registry and loaded beside the heightmap data. Custom blocks still use the transported native collision boxes. For equal tops, Bedrock 1.26.70.3 compares the squared distance between the query center and each shape center. Exact ties keep the first shape. The Java scan visits X then Z.

## Validation and remaining limits

`ActorStepSoundsTest` covers the tallest shape, distance and order at equal heights, the floored minimum corner, plane crossing and the position fallback. `CollisionShapeDataTest` checks the generated table's state and box indices and representative stone, slab, snow and fence states.

A local Bedrock 1.26.71.1 server moved three cows along separate paths at height 80. Replaying the same movement on Java 26.4.1 gave 67 step packets per cow. Amethyst and budding amethyst each added 25 chimes. Stone added none. Before the fix, the same replay produced no cow steps or chimes. The lab recorded packets with audio muted.

Equal-height ties and per-block random behavior still need a native comparison. Powder-snow climbing needs Bedrock entity and equipment components that the translator does not retain.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0175-play-client-timed-bedrock-ambient-and-heartbeat-sounds.patch#L7-L140)
