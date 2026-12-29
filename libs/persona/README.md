# Persona

Use `LimbSide` to preserve recipe flags when changing arms or legs. Send the edit request from `CharacterProfiles` and update the local profile after confirmation.

Convert a Bedrock Character Creator preview from binary glTF (GLB) to a texture atlas, geometry JSON and a resource patch. Assemble equipped pieces and animated layers without Minecraft or ViaBedrock.

Parse account slots and prepare copy, selection and deletion requests with `CharacterProfiles`. Use `AppearanceFiles` to save PNGs. The host authenticates the account and submits changes.

Use JDK 25 and add Persona to your Gradle build.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "persona") }
    }
}
dependencies { implementation("net.pistonmaster.stackanvil:persona:0.4.0") }
```

```java
import net.pistonmaster.stackanvil.persona.PersonaModel;

class PersonaExample {
    static void decode(byte[] glbBytes) throws Exception {
        var preview = PersonaModel.convert(glbBytes);
        var atlas = preview.atlas();
        String geometry = preview.geometry();
        String patch = preview.resourcePatch();
    }
}
```

For equipped characters, implement `PersonaStyle` with the selected recipes, arm width, body size and skin color. Supply one `PersonaPack` per authorized piece. The host provides layer order, validates pack paths and decodes images and masks.

Pass the preview, style and packs to `PersonaAssembler.assemble`. To start from a local skeleton instead, use `PersonaBody.assemble` to build the base model first. Pass null for both cape arguments when no cape is equipped. The returned model contains animation strips and their frame counts, types and expressions.

The add-on handles sign-in, ownership, downloads, wardrobe state and network serialization. This library includes no game assets.

Run `bash libs/persona/gradlew -p libs/persona check` from the repository root.
