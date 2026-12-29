# bedrock-actors

Index live Bedrock actors by runtime ID, unique ID and lifetime.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-actors") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-actors:0.2.0")
}
```

## Look up a live actor

```java
import net.pistonmaster.stackanvil.actors.ActorRegistry;

class ActorsExample {
    static ActorRegistry.Identity lookup(ActorRegistry<ActorRegistry.Identity> actors, long runtimeId) {
        return actors.getByRuntimeId(runtimeId);
    }
}
```

## Host responsibilities

Use `EquipmentPlayback` to retain each slot’s animation clock until the item changes or leaves the slot.

Supply an identity for each actor and a cleanup callback for retired entries. Use a fresh lifetime UUID on respawn. Decode metadata and equipment updates in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-actors/gradlew -p libs/bedrock-actors check
```
