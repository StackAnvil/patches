# bedrock-emotes

Read emote packs and track playback time and movement for each player.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-emotes") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-emotes:0.2.0")
}
```

## Read an unpacked emote

```java
import java.io.IOException;
import java.util.Map;
import net.pistonmaster.stackanvil.emotes.EmotePack;

class EmotesExample {
    static EmotePack load(String packId, Map<String, byte[]> files) throws IOException {
        return EmotePack.read(packId, files);
    }
}
```

## Host responsibilities

Use `EmoteWheel.equip` after a loadout change and `advertise` when assets become ready. Call `resetConnection` before advertising to a new server.

Supply the pack files by path. Decode the animation for your renderer and pass it to `EmotePlayback`. Use the same monotonic clock for receipt and sampling so a slow load does not restart the emote.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-emotes/gradlew -p libs/bedrock-emotes check
```
