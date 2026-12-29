# bedrock-blob-cache

Share pending blob requests and validate responses.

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
import net.pistonmaster.stackanvil.blobcache.BlobRequests;
import java.util.Map;

class BlobRequestsExample {
    static BlobRequests session(Map<Long, byte[]> cache) {
        return new BlobRequests(cache::containsKey, cache::get);
    }
}
```

## Host responsibilities

Use one event loop per session. Supply the hash function and storage callbacks. Use `BlobStore` to limit retained bytes. Pass `store::put` to `accept` after you receive the response.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-blob-cache/gradlew -p libs/bedrock-blob-cache check
```
