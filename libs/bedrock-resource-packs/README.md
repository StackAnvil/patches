# bedrock-resource-packs

Track pack readiness, verify downloaded chunks and order the pack stack.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-resource-packs") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-resource-packs:0.2.0")
}
```

## Resolve pack priority

```java
import net.pistonmaster.stackanvil.packs.PackOrder;
import java.util.List;

class PacksExample {
    static List<String> stack() {
        return PackOrder.topToBottom(List.of("builtin"), List.of("vanilla"), List.of("server"));
    }
}
```

## Host responsibilities

Share an `ArchiveCache` across readers. Provide a byte count for each decoded archive and bypass the cache for oversized encoded inputs.

Negotiate pack IDs and enforce download budgets before allocating buffers. Feed chunks into `PackDownload` and call `verify()` before loading an archive. The server pack has highest priority in this example.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-resource-packs/gradlew -p libs/bedrock-resource-packs check
```
