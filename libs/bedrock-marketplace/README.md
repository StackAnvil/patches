# bedrock-marketplace

Query the Marketplace catalog, validate downloads, and read owned skin packs.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-marketplace") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-marketplace:0.1.0")
}
```

## Read owned packs from a store response

```java
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.List;
import net.pistonmaster.stackanvil.marketplace.OwnedSkinPacks;

class MarketplaceExample {
    static List<OwnedSkinPacks.Item> packs(JsonObject response) throws IOException {
        return OwnedSkinPacks.parse(response);
    }
}
```

## Host responsibilities

Manage account credentials, purchases, and licensed content in the host. Call `OwnedSkinPacks.validatePublished` before using a published item for the selected pack.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-marketplace/gradlew -p libs/bedrock-marketplace check
```
