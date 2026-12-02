Falling blocks always rendered as Java's default block. Bedrock sends the block runtime ID in the falling block's `VARIANT` field, while Java reads the block state from the spawn packet's data field. This translates the ID with the same block-state mapping used for chunks; an unknown ID keeps Java's default.

Falling blocks and primed TNT also rendered half a block above their Bedrock position. Bedrock sends these 0.98-block actors at their vertical center, while Java places an entity at its base. This gives both actor types a 0.49 height offset through the same `eyeOffset` path that boats use, so spawn, movement and Java-side positions convert in both directions.

## Evidence

Bedrock Dedicated Server 1.26.66.1 on a flat world, recorded through a NetherNet client:

- `summon tnt` at feet y -60 arrives as `AddActor` y -59.51.
- Sand placed at block y -55 above air arrives as a `minecraft:falling_block` at y -54.54, one tick into its fall.

Lifeboat's lobby spawns falling blocks with variants such as 17713. On The Hive, Hide and Seek disguises hiders as falling blocks snapped to block centers such as y 65.5. Without the offset every disguise floated above the floor.

## Validation

- `FallingBlockSpawnTest` covers a mapped, an unknown and a missing variant.
- `CenteredBlockEntityTest` covers TNT and a falling block in both directions and checks that other actors keep their position.
