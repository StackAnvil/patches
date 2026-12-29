# bedrock-lighting

Compute sky and block light across chunk boundaries. Propagate increases in block light incrementally.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-lighting") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-lighting:0.1.0")
}
```

## Light the center chunk

```java
import net.pistonmaster.stackanvil.lighting.ChunkLight;
import net.pistonmaster.stackanvil.lighting.RegionLighting;

class LightingExample {
    static ChunkLight light(int[][][] region, byte[] emission, byte[] opacity) {
        return RegionLighting.computeCenterLight(region, 24, true, emission, opacity);
    }
}
```

## Host responsibilities

Supply a 3 by 3 region with the center at index 4. This example uses 24 sections per chunk and sky light. Index both lookup tables by block state ID. Recompute the region when light decreases.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-lighting/gradlew -p libs/bedrock-lighting check
```
