## Suggested verification

Try an adventure item on a listed block and an unlisted block. Check both placement and destruction restrictions.

## Local regression coverage

A protocol 2259 Java replay targeted the same block four times. The client sent start and abort actions with a builder grant and after the world became mutable. It sent neither action in an immutable world without the grant or after an Editor layer revoked it. This fixture checked outbound actions only.

`BlockRegistryNamesTest`, `NativeItemHoverTextTest`, `NativeEquipmentHoverTextTest`, `PlayerGameTypePacketTest`
