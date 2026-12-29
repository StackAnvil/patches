# bedrock-items

Check stack eligibility, storage filters and nested bundle weights.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-items") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-items:0.1.0")
}
```

## Check a damaged stack

```java
import net.pistonmaster.stackanvil.items.ItemStacking;

class ItemsExample {
    static boolean acceptsDamage(short damage) {
        return ItemStacking.stackable(64, true, false, damage);
    }
}
```

## Host responsibilities

Decode item tags into typed values. Supply each item’s storage properties, container ID and children to `StorageWeight.Source`. Reject recursive or incomplete results.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-items/gradlew -p libs/bedrock-items check
```
