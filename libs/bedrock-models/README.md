# bedrock-models

Compose bone transforms and resolve locators for attached models.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-models") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-models:0.3.0")
}
```

## Compose a child transform

```java
import java.util.Map;
import java.util.HashMap;
import org.joml.Matrix4f;
import net.pistonmaster.stackanvil.models.BoneMatrices;

class ModelsExample {
    static Matrix4f hand() {
        return BoneMatrices.global("hand", Map.of("hand", "arm"), Map.of(),
                new HashMap<>(), (matrix, bone) -> matrix.translate(0, 1, 0));
    }
}
```

## Host responsibilities

Call `MaterialFeatures.supported` after checking the shader family, depth and blend state.

Supply an acyclic bone hierarchy and local transforms from the model loader. Use a fresh cache for each pose and keep mesh construction, materials and rendering in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-models/gradlew -p libs/bedrock-models check
```
