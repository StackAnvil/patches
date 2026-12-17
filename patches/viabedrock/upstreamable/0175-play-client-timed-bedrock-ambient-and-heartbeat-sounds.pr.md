# feat(sounds): play client-timed Bedrock ambient and heartbeat sounds

## Purpose

Play the native ambient, heartbeat, gallop, lava-step and ordinary step sounds for remote actors from their translated positions and ground state, instead of waiting for server sound events. The same change resolves the standing block with the native collision-shape rule.

## Design constraints

Client-timed actor sounds follow the native per-actor systems: step distance, climbing, scaffolding, water, flying, horse gallop, camel sand, lava and the amethyst chime. The translation keeps the sound requests in the actor tick and sends them through the level sound event translation. Local player steps stay on Java.

The standing block query asks for the tallest collision shape that crosses a flat box 0.2 below the actor's feet and uses the floored minimum corner of that shape. The shape table is generated from the Java 26.3 block-state registry and loaded beside the heightmap data. Custom blocks still use the transported native collision boxes. Equal tops keep the first shape in x, then z order, which is the documented approximation for the native block-source order.

## Validation and remaining limits

`ActorStepSoundsTest` covers the tallest shape, equal tops, the floored minimum corner, plane crossing and the position fallback. `CollisionShapeDataTest` checks the generated table's state and box indices and representative stone, slab, snow and fence states.

The generated table has 35,723 Java 26.3 states and 67,439 boxes. The generator now targets 26.3 and includes the collision-shape dump.

Powder-snow climbing is not reproduced because the Bedrock entity and equipment component sets are not retained. No in-game step-sound capture was taken, so the tie-break and any per-block native random behavior remain unverified.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0175-play-client-timed-bedrock-ambient-and-heartbeat-sounds.patch#L7-L140)
