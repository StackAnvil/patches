## Suggested verification

Try an adventure item on a listed block and an unlisted block. Check both placement and destruction restrictions. Toggle `showTags` while the inventory is open. Only the block lists should appear or disappear.

## Local regression coverage

A protocol 2259 Java replay targeted the same block four times. The client sent start and abort actions with a builder grant and after the world became mutable. It sent neither action in an immutable world without the grant or after an Editor layer revoked it. This fixture checked outbound actions only.

On BDS 1.26.71.1, the Java inventory followed two changes to `showTags` without reopening. With the lists hidden, the player broke stone, placed cobblestone on stone and could not break an unlisted iron block.

`AdventureModeBlocksTest`, `BlockRegistryNamesTest`, `NativeItemHoverTextTest`, `NativeEquipmentHoverTextTest`, `PlayerGameTypePacketTest`
