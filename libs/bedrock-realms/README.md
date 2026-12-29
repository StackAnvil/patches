# bedrock-realms

Read and manage Realms, memberships, world transfers, and stories.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-realms") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-realms:0.1.0")
}
```

## Look up a Realm name

```java
import java.util.concurrent.CompletableFuture;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;
import net.pistonmaster.stackanvil.realms.RealmAccount;

class RealmsExample {
    static CompletableFuture<String> name(RealmAccount account, long id) {
        return new BedrockRealmHubService(account, id).world()
                .thenApply(world -> world.get("name").getAsString());
    }
}
```

## Host responsibilities

Supply current credentials and client version information through `RealmAccount`. Use `StoryAccount` for stories. Choose the active Realm and confirm changes with the player.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-realms/gradlew -p libs/bedrock-realms check
```
