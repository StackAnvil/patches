# bedrock-pack-conversion

Identify conversion inputs and schedule bounded conversion work.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-pack-conversion") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-pack-conversion:0.1.0")
}
```

## Example

```java
import net.pistonmaster.stackanvil.packconversion.PackFingerprint;
import java.util.List;

class PackFingerprintExample {
    static String key(PackFingerprint.Source source) {
        return PackFingerprint.fingerprint("client", 1, 1, "v1", List.of(source));
    }
}
```

## Host responsibilities

Supply the pack files in stack order. Convert and store the result in your host. Stop the executor on shutdown.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-pack-conversion/gradlew -p libs/bedrock-pack-conversion check
```
