# bedrock-movement

Calculate flight, gliding, swimming, friction, fluid currents and collision responses.

Use `BoatPhysics` for paddle forces, `RidingPhysics` for jumping and steering, and `VehicleSession` to reject stale epochs and duplicate frames.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-movement") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-movement:0.2.0")
}
```

## Apply water drag to one movement step

```java
import net.pistonmaster.stackanvil.movement.MotionVector;
import net.pistonmaster.stackanvil.movement.WaterMovement;

class MovementExample {
    static MotionVector drift() {
        var velocity = new MotionVector(1, 0, 0);
        return WaterMovement.damp(velocity, 0, false, false, 0.8F, false);
    }
}
```

## Host responsibilities

Supply actor attributes, input and world collision boxes. Apply the result in the correct order for your simulation. The host samples the view direction for gliding and manages prediction history.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-movement/gradlew -p libs/bedrock-movement check
```
