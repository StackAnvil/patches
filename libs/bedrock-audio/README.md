# Bedrock Audio

Use `Music.Queue` to decide when to start and fade tracks. Apply its effects to the music channel. Use `PlaybackClock` to track pauses and pitch changes while decoding a stream.

Decode single-stream FSB5 banks (PCM16 or FADPCM) and StackAnvil Opus bundles (SAOP) without a Minecraft client or audio device.

Use JDK 25 and add the library to your Gradle build.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-audio") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-audio:1.0.0")
}
```

```java
import net.pistonmaster.stackanvil.audio.BedrockAudio;

class BedrockaudioExample {
    static void decode(byte[] bytes) throws Exception {
        BedrockAudio audio = BedrockAudio.decode(bytes);
        byte[] pcm = audio.pcm();
    }
}
```

The decoder reads the file header because bundled Opus files keep their original `.fsb` paths.
It returns interleaved, signed 16-bit little-endian PCM. The caller owns the byte array.
The sample count and loop positions use frames per channel. The loop end is exclusive. Zero means no loop.
The decoder throws `IOException` for invalid data, unsupported formats, inputs over 32 MiB or decoded audio over 64 MiB.


Use `PlaybackSchedule` and `BedrockSoundEnvelope` with one monotonic nanosecond clock. Feed decoded frames to `PcmPlayback` and report processed buffers.
## Build and test

Run `./gradlew check` in this directory or `bun run build viafabricplus-bedrock` from the repository root.
The stack build uses the local Gradle project. The add-on handles WAV, Vorbis, resource selection and playback.

Run `./gradlew publishToMavenLocal` for a standalone consumer. The local coordinate is
`net.pistonmaster.stackanvil:bedrock-audio:1.0.0-local`. Gradle includes Concentus at runtime.
From the repository root, run `bun run libs versions`. Read the `bedrock-audio` entry in `libs/build/releases.properties` for the development version.

See [LICENSE](LICENSE) and the [third-party notices](src/main/resources/META-INF/licenses/).
