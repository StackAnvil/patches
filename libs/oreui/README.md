# OreUI

Render Bedrock-style text, images and themed controls on Minecraft Java 26.4.1.
The host owns the screens, input, resource selection and network state.
This library does not run Bedrock screen scripts or distribute game assets.

- **oreui-core** measures and wraps text, resolves theme values, and prepares glyphs and animation frames without Minecraft.
- **oreui-minecraft** submits glyphs and images to the client and manages texture atlases and shaders.
- **oreui-native** builds the [HarfBuzz shaping engine](oreui-native/README.md). Java supplies FreeType callbacks through LWJGL.

## Use the published libraries

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeGroup("net.pistonmaster.stackanvil") }
    }
    maven("https://libraries.minecraft.net/")
    maven("https://maven.fabricmc.net/")
}

dependencies {
    implementation("net.pistonmaster.stackanvil:oreui-minecraft:0.1.0")
    runtimeOnly("net.pistonmaster.stackanvil:oreui-native:0.1.0")
}
```

The Minecraft adapter depends on `oreui-core`. Use the core directly for
layout outside Minecraft. The host supplies the LWJGL native libraries.
The native JAR contains HarfBuzz for Linux, macOS and Windows on x64 and arm64.

## Build and test

StackAnvil uses Gradle composite builds. Change the library and its consuming patch in one PR.
Run `bun run build viafabricplus-bedrock` from the repository root to test both together.
Standalone upstream builds use the published Maven dependencies.

For a library-only build, use JDK 25 and change to `libs/oreui`. Run `./gradlew build` for both Java modules or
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


## Development builds

CI builds and tests the native engine for six platforms. It stages the three Maven modules after the add-on passes.
The Maven publisher imports successful main builds hourly. The version uses the Git tree ID of this directory.
Run `git rev-parse HEAD:libs/oreui` and prefix the result with `0.1.1-dev.` to get the exact version.
Identical trees reuse the same version. The stable example above remains pinned.

To stage the modules locally, merge the six engine directories into one directory that contains `assets/`.
Run `./gradlew -PoreUiEngines=/absolute/path/to/engines publishAllPublicationsToStagingRepository`.
Gradle writes the files to `build/maven/`.
