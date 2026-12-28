# OreUI

Render Bedrock-style text, images and themed controls on Minecraft Java 26.4.1.
The host owns the screens, input, resource selection and network state.
This library does not run Bedrock screen scripts or distribute game assets.

- **oreui-core** measures and wraps text, resolves theme values, and prepares glyphs and animation frames without Minecraft.
- **oreui-minecraft** submits glyphs and images to the client and manages texture atlases and shaders.
- **oreui-native** builds the [HarfBuzz shaping engine](oreui-native/README.md). Java supplies FreeType callbacks through LWJGL.

## Build and test

Use JDK 25. Run `./gradlew build` for both Java modules or
`./gradlew :oreui-core:build --configure-on-demand` for the core alone.
Run `./gradlew publishToMavenLocal` to install the two Java artifacts locally
under `net.pistonmaster.stackanvil`.

Pass `-PbedrockOreUiShaper=/absolute/path/to/resources` for native tests and
`-PbedrockOreUiAssets=/absolute/path/to/assets-root` for tests that need a local
OreUI bundle. Each directory must contain the corresponding `assets/` tree.
Set `STACKANVIL_NATIVE_FONT_GPU_TESTS=1` to run the EGL shader tests.

## Host requirements

Enable native access for the Java runtime. Supply the verified archive and its
manifest to `OreUiAssets.read` and pass the result and an `OreUiShaper` to
`OreUiText`. The convenience method `OreUiText.bundled()` reads the StackAnvil
resource paths from the classpath. Close text and texture resources on reload.

For Fabric, apply the [access rules](oreui-minecraft/src/main/resources/oreui.accesswidener)
and implement `OreUiGraphics` on `GuiGraphicsExtractor` with a mixin accessor
for the current GUI render state.

Extracted from [StackAnvil's ViaFabricPlus Bedrock patches](https://github.com/StackAnvil/patches).
The original notices remain in the sources. See [LICENSE](LICENSE) and
[HarfBuzz licensing](oreui-native/COPYING).
