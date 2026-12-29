# nethernet

Discover Bedrock worlds on the LAN and negotiate HTTP signaling for direct connections.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "nethernet") }
    }
    maven("https://repo.opencollab.dev/maven-snapshots") {
        content {
            includeGroup("org.cloudburstmc.netty")
            includeGroup("dev.opencollab")
        }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:nethernet:0.1.0")
}
```

## Find compatible worlds with free slots

```java
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.pistonmaster.stackanvil.nethernet.BedrockLanDiscovery;
import net.pistonmaster.stackanvil.nethernet.BedrockLanWorld;

class FindWorlds {
    static CompletableFuture<List<BedrockLanWorld>> available(int protocol) {
        return BedrockLanDiscovery.discover().thenApply(worlds ->
                worlds.stream().filter(w -> w.compatible(protocol) && !w.full()).toList());
    }
}
```

## Host responsibilities

Choose a world and manage the transport connection, authentication and shutdown. Handle discovery failures and an empty result separately. Move UI updates to the client thread.

## Run the tests

From the repository root, run

```sh
bash libs/nethernet/gradlew -p libs/nethernet check
```
