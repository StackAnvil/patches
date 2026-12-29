# bedrock-animation

Drive animation clocks, select controller transitions and blend bone poses.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-animation") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-animation:0.3.0")
}
```

## Select the first matching transition

```java
import net.pistonmaster.stackanvil.animation.AnimationLayers;
import java.util.List;

class AnimationExample {
    static String next(boolean moving) {
        return AnimationLayers.transition(List.of("walk", "idle"), state -> moving || state.equals("idle"), state -> state);
    }
}
```

## Host responsibilities

Apply server commands to `AnimationControllers` and resolve each snapshot against the actor’s animation resources.

Evaluate MoLang conditions and sample bone transforms in the host. Keep a separate `PlaybackClock` for each animation and call `finishEvents()` after dispatching the timeline events for a frame.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-animation/gradlew -p libs/bedrock-animation check
```
