# Bedrock Shapes

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-shapes") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-shapes:0.1.0")
}
```

## Compute a shape deadline

```java
import net.pistonmaster.stackanvil.shapes.DebugShape;

class DebugShapeExample {
    static void example() {
        long expires = DebugShape.expiry(2.5F, System.nanoTime());
    }
}
```

## Host responsibilities

Decode shape updates and merge them by network ID. Pass the result to `ShapeLines.lines`, transform its local coordinates and remove expired shapes.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-shapes/gradlew -p libs/bedrock-shapes check
```
