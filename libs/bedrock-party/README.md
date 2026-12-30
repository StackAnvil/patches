# bedrock-party

Manage party membership, invitations, lobby privacy and chat.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeGroup("net.pistonmaster.stackanvil") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-party:0.1.1")
}
```

## List joinable parties

```java
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.pistonmaster.stackanvil.party.PartyAccount;
import net.pistonmaster.stackanvil.party.PartyService;

class PartyExample {
    static CompletableFuture<List<PartyService.Party>> list(PartyAccount account) {
        return PartyService.findJoinable(account);
    }
}
```

## Host responsibilities

Supply fresh credentials through `PartyAccount`. Keep one active account per process and call `PartyService.reset()` on sign-out. The host receives invitation notifications, adds login claims and handles travel. Allow `bedrock-social` from the same Maven repository for destination data.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-party/gradlew -p libs/bedrock-party check
```
