# bedrock-interactions

Calculate picking eye positions and project placement hits onto block ledges.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-interactions") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-interactions:0.2.0")
}
```

## Project a placement ray

```java
import net.pistonmaster.stackanvil.interactions.LedgePlacement;

class InteractionsExample {
    static boolean hitsLedge() {
        var eye = new LedgePlacement.Point(.5, 2, .5);
        var end = new LedgePlacement.Point(2, 0, .5);
        return LedgePlacement.project(0, 0, 0, eye, end, 45) != null;
    }
}
```

## Host responsibilities

Pass the physical actor bounds to `PickingReach.actor`. Use `PickingReach.block` for the separate block-center check.

Supply the block coordinates, eye, ray endpoint and pitch in degrees. Check reach and collision against the current world and send the resulting interaction.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-interactions/gradlew -p libs/bedrock-interactions check
```
