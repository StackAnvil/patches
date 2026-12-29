# bedrock-palettes

Assign runtime block IDs and pack indices into padded 32-bit words.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-palettes") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-palettes:0.1.0")
}
```

## Pack 3-bit indices

```java
import net.pistonmaster.stackanvil.palettes.PackedIndices;

class PalettesExample {
    static int[] encode(int[] indices) {
        return PackedIndices.pack(indices.length, 3, i -> indices[i]);
    }
}
```

## Host responsibilities

Supply a hash function for hashed network IDs or pass `null` for sequential IDs. Read and write the packed words in the byte order required by the packet.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-palettes/gradlew -p libs/bedrock-palettes check
```
