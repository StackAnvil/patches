# bedrock-chunks

Track early chunk packets and schedule subchunk requests within a changing load window.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-chunks") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-chunks:0.3.0")
}
```

## Check a chunk against the load window

```java
import net.pistonmaster.stackanvil.chunks.ChunkWindow;

class ChunksExample {
    static boolean visible(int x, int z) {
        return ChunkWindow.contains(x, z, 10, -5, 8);
    }
}
```

## Host responsibilities

Use `BlockPredictions` to track chained placements. Report authoritative updates before polling acknowledgements with a monotonic clock.

Pass chunk coordinates and the current packet origin to `SubChunkRequests`. Supply the offset limits and packet budget, transmit each batch and complete its entries on reply. Forget queued and pending entries when a chunk unloads.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-chunks/gradlew -p libs/bedrock-chunks check
```
