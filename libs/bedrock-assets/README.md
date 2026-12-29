# bedrock-assets

Read prepared Bedrock resource bundles and verify the protocol version, file paths and checksums.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-assets") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-assets:0.3.0")
}
```

## Load a bundle from an in-memory archive map

```java
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import net.pistonmaster.stackanvil.assets.BedrockAssets;

class LoadAssets {
    static Map<String, byte[]> load(byte[] manifest, String protocolVersion,
            Map<String, byte[]> archives, Map<String, byte[]> ui) throws IOException {
        return BedrockAssets.readFiles(BedrockAssets.json(manifest), protocolVersion, name -> {
            byte[] data = archives.get(name);
            if (data == null) throw new IOException("Missing archive " + name);
            return new ByteArrayInputStream(data);
        }, ui::get);
    }
}
```

## Host responsibilities

Use `ConvertedPacks` for a bounded cache of converted packs. Supply stable cache keys and byte weights. Use `PackFiles` to evict old archives while retaining active paths.

Filter names with `VanillaPacks.packName` before sorting by `PACK_ORDER`. Keep version views in a bounded `VanillaPacks.Cache` and resolve overrides from the last layer first.

Supply licensed game files. The [Bun preparation code](bun/index.ts) builds the bundle through the [repository script](../../scripts/bundle-bedrock-assets.ts). The Java artifact contains the reader only. Key archives by resource name, including `BedrockAssets.CORE_IMAGES` when needed. Restrict resource lookups to the bundle.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-assets/gradlew -p libs/bedrock-assets check
```
