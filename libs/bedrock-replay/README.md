# bedrock-replay

Record Bedrock packet payloads, inspect journals and schedule playback with `ReplayTimeline`.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-replay") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-replay:0.4.0")
}
```

## Count clientbound packets in a journal

```java
import java.io.IOException;
import java.nio.file.Path;
import net.pistonmaster.stackanvil.replay.PacketJournal;

class InspectReplay {
    static long count(Path journal, int protocol) throws IOException {
        return PacketJournal.read(journal, protocol).stream()
                .filter(PacketJournal.Entry::clientbound)
                .count();
    }
}
```

## Host responsibilities

Use `PhysicalSteps` for live corrections and deferred physics. Run `apply` after the rewind and record each due step in the current frame.

Save a matching world snapshot with `ReplayCheckpoints` and restore it on seek. Advance from that checkpoint to the requested time.

Build a `PacketIndex` from an ordered journal. Use `packets` to select a direction and ID or `between` for a time interval in nanoseconds. The end time is exclusive.

Supply the protocol number used during capture. Keep journals private. Your host handles NetherNet connections, packet decoding and request matching. Pass monotonic nanosecond timestamps to the playback clock.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-replay/gradlew -p libs/bedrock-replay check
```
