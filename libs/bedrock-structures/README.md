# bedrock-structures

Match structure template replies, preserve editor settings and calculate preview bounds.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-structures") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-structures:0.1.0")
}
```

## Detect the interior of a structure

```java
import net.pistonmaster.stackanvil.structures.StructureSettings;
import java.util.List;

class StructuresExample {
    static StructureSettings.Area interior() {
        var origin = new StructureSettings.Position(0, 64, 0);
        var corner = new StructureSettings.Position(5, 68, 4);
        return StructureSettings.detect(origin, List.of(corner)).orElseThrow();
    }
}
```

## Host responsibilities

Filter corner blocks by name and range before detection. Supply the currently loaded chunk to `TemplateQueries.complete` so replies for unloaded chunks cannot update replacements. Draw the preview and send edits in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-structures/gradlew -p libs/bedrock-structures check
```
