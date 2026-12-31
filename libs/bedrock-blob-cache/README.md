# bedrock-blob-cache

Keep frequently used blobs in a cache with a byte limit.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-blob-cache") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-blob-cache:0.1.0")
}
```

## Example

```java
import net.pistonmaster.stackanvil.blobcache.BlobStore;

class BlobStoreExample {
    static BlobStore session(long maximumBytes) {
        return new BlobStore(maximumBytes);
    }
}
```

## Host responsibilities

Use one event loop per session. Validate each payload before calling `put`. Handle a missing entry when `read` returns `null`.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-blob-cache/gradlew -p libs/bedrock-blob-cache check
```
