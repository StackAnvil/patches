# bedrock-servers

Read featured servers, player counts, NetherNet join responses and server status.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-servers") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-servers:0.1.0")
}
```

## Read a server status response

```java
import net.pistonmaster.stackanvil.servers.ServerStatus;

class ServersExample {
    static int online(String body) throws java.io.IOException {
        return ServerStatus.parse(body, 0).players();
    }
}
```

## Host responsibilities

Supply the current game version, protocol names and default port. Keep account tokens, HTTP requests, saved servers and NetherNet connections in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-servers/gradlew -p libs/bedrock-servers check
```
