# bedrock-environment

Resolve fog layers, interpolate changes between media and compute classic lightmap colors.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-environment") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-environment:0.3.0")
}
```

## Resolve air fog at a render distance of 128 blocks

```java
import java.util.List;
import net.pistonmaster.stackanvil.environment.FogSetting;
import net.pistonmaster.stackanvil.environment.FogStack;
import net.pistonmaster.stackanvil.environment.FogState;

class FogExample {
    static FogSetting sample(FogState state) {
        return FogStack.resolve(state, "air", List.of("minecraft:plains"), 128);
    }
}
```

## Host responsibilities

Feed legacy time and clock packets to `WorldClocks` and pass game ticks when sampling a dimension.

Update the rain weight with `Weather.weatherWeight` and pass it to `weatherBlend`. Use `applySunrise` for the directional sky tint and `cloudFog` to check cloud visibility.

Supply the current fog commands, resource pack defaults and biome samples. If no layer defines the requested medium, the result is `null`. Keep your current fog in that case. The host uploads lighting data and draws the scene.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-environment/gradlew -p libs/bedrock-environment check
```
