# OreUI shaping engine

StackAnvil builds both Java modules from [OreUI](../../libs/oreui/README.md).
Local builds use the pinned native JAR from StackAnvil Maven.
The installer checks the JAR digest before extraction, then verifies each engine's architecture,
HarfBuzz source and patch digests, binary checksum and license.

Run `bun run shaper install` to populate the local cache and print the resource directory.
Use `--output <directory>` to install into a new directory.
Run `bun run shaper verify` to check all six engines, or
`bun run shaper verify <directory> <platform-architecture>` to check one.

For a direct add-on Gradle build, pass `-PbedrockOreUiShaper=<directory>`.
Set `STACKANVIL_OREUI_SHAPER_RESOURCES` to use an existing installation with the stack tools.
A local override must include the host engine. CI and releases require all six.
The finished add-on must contain the exact verified resources.

CI and releases build the [native module](../../libs/oreui/oreui-native/README.md) for all six platforms.
To test native changes locally, set the override to the CMake installation directory.
When you refresh the local cache pin, update [source.json](source.json) with the published native JAR version and digest.
