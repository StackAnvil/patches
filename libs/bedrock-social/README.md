# bedrock-social

Read party destinations and provide account callbacks for social features.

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

## Read a party destination

```java
import com.google.gson.JsonObject;
import net.pistonmaster.stackanvil.social.BedrockPartyDestination;

class SocialExample {
    static BedrockPartyDestination destination(JsonObject lobby) {
        return BedrockPartyDestination.parse(lobby);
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
