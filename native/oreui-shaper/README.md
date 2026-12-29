# OreUI shaping engine

The add-on uses the published [OreUI](https://github.com/StackAnvil/oreui) core and Minecraft JARs.
The stack build downloads the matching native JAR from StackAnvil Maven.
It checks the JAR digest before extraction, then verifies each engine's architecture,
HarfBuzz source and patch digests, binary checksum and license.

Run `bun run shaper install` to populate the local cache and print the resource directory.
Use `--output <directory>` to install into a new directory.
Run `bun run shaper verify` to check all six engines, or
`bun run shaper verify <directory> <platform-architecture>` to check one.

For a direct add-on Gradle build, pass `-PbedrockOreUiShaper=<directory>`.
Set `STACKANVIL_OREUI_SHAPER_RESOURCES` to use an existing installation with the stack tools.
A local override must include the host engine. CI and releases require all six.
The finished add-on must contain the exact verified resources.

When upgrading, update the Maven URL and version in [source.json](source.json)
and the [add-on patch](../../patches/viafabricplus-bedrock/upstreamable/shape-ore-ui-text-and-glyphs.patch) together.
Update the pinned native JAR digest and check the HarfBuzz identity and [license](COPYING).
Build changes belong in [oreui-native](https://github.com/StackAnvil/oreui/tree/main/oreui-native).
