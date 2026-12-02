Opening the ViaFabricPlus protocol picker with the 5.1.4 release crashes while loading `ProtocolSlot`. The release returns a `SpriteId` from the icon lookup, while StackAnvil's pinned 5.1.4 snapshot returns an `Identifier`.

The mixin accepts either signature and requires exactly one match. It uses the block atlas for the Bedrock sprite and preserves the standalone Bedrock texture on the snapshot. Java protocol entries and the default icon still use ViaFabricPlus's lookup.

A headless Fabric Loader 0.20.1 test on Minecraft 26.3 reproduced the original injection failure on the release. With the patched class, the protocol row loaded and the Bedrock, Java and default icons resolved on both versions. The patch also applies and builds on the pinned add-on upstream without StackAnvil setup.
