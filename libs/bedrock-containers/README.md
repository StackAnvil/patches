# bedrock-containers

Track trade responses, furnace slots and bundle transfers.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-containers") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-containers:0.2.0")
}
```

## Start a trade

```java
import net.pistonmaster.stackanvil.containers.TradeSession;

class ContainersExample {
    static void buy(TradeSession session, int requestId, int offerId, int revision) {
        session.begin(requestId, offerId, 1, revision, false);
    }
}
```

## Host responsibilities

Use `Cartography.priority` to identify the primary map. Pass map eligibility checks to `Cartography.action` before selecting a recipe.

Send the trade request and call `offersReplaced()` when the server refreshes stock. Apply `respond()` only for a matching request. Supply slot access and swap callbacks for bundles.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-containers/gradlew -p libs/bedrock-containers check
```
