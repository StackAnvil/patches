# bedrock-creative

Register creative groups and build category and search views.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-creative") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-creative:0.1.0")
}
```

## Example

```java
import net.pistonmaster.stackanvil.creative.CreativeIndex;
import java.util.List;

class CreativeIndexExample {
    static List<String> groups(List<String> names) {
        return CreativeIndex.register(names, name -> 1, name -> name);
    }
}
```

## Host responsibilities

Assign item categories before you build the index. Keep item data and permission checks in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-creative/gradlew -p libs/bedrock-creative check
```
