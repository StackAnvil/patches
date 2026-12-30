# bedrock-social

Load Xbox profiles, presence, friends, and requests.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-social") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-social:0.1.1")
}
```

## List friends

```java
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.pistonmaster.stackanvil.social.BedrockSocialService;
import net.pistonmaster.stackanvil.social.SocialAccount;

class SocialExample {
    static CompletableFuture<List<BedrockSocialService.SocialUser>> friends(SocialAccount account) {
        return BedrockSocialService.friends(account);
    }
}
```

## Host responsibilities

Supply a fresh Xbox authorization header through `SocialAccount`. Implement its optional callbacks to cache names and images. Handle party signaling and game connections in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-social/gradlew -p libs/bedrock-social check
```
