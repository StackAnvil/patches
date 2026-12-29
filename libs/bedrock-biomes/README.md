# bedrock-biomes

Assign custom biome IDs, resolve fog overrides and calculate grass and foliage colors.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-biomes") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-biomes:0.1.0")
}
```

## Calculate a grass tint

```java
import net.pistonmaster.stackanvil.biomes.VegetationColor;

class BiomesExample {
    static int grass(float temperature, float downfall) {
        return VegetationColor.GRASS.color(temperature, downfall);
    }
}
```

## Host responsibilities

Read the biome registry for each world. Use a fresh `BiomeIds.Registry` for each replacement. Keep packet parsing and world sampling in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-biomes/gradlew -p libs/bedrock-biomes check
```
