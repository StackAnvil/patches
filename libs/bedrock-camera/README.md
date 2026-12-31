# bedrock-camera

Blend camera poses and sample spline paths, field of view, fades and shake.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    maven("https://jitpack.io") { content { includeGroup("com.github.AlexProgrammerDE.CubeConverter") } }
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-camera") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-camera:0.2.1")
}
```

## Sample a two-second transition at its midpoint

```java
import net.pistonmaster.stackanvil.camera.CameraEase;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.pistonmaster.stackanvil.camera.CameraPoseTimeline;

class CameraExample {
    static CameraPose midpoint(CameraPose start, CameraPose target) {
        var timeline = new CameraPoseTimeline();
        timeline.begin(start, 2, CameraEase.LINEAR);
        return timeline.advance(1, target, null);
    }
}
```

## Host responsibilities

Pass collision boxes to `CameraRaycast` and `CameraAimAssistBlocks`. Keep one `FollowRuntime` per camera and supply the current actor samples.

Keep a timeline for each active blend. Advance it by elapsed seconds. Supply actor poses and raycasts for tracking and collision avoidance. Your host decodes instructions and applies the resulting pose to the view.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-camera/gradlew -p libs/bedrock-camera check
```
