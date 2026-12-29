# bedrock-attributes

Evaluate Bedrock attribute modifiers and clamp values to their effective bounds.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-attributes") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-attributes:0.1.0")
}
```

## Clamp a health update

```java
import net.pistonmaster.stackanvil.attributes.Attribute;

class AttributesExample {
    static float health(float incoming) {
        return new Attribute("minecraft:health", incoming, 0, 20).computeClampedValue();
    }
}
```

## Host responsibilities

Map packet operations and operands by name. Use `computeCurrentValue()` to apply modifiers to the default value. Use `withValue(value).computeClampedValue()` to clamp a calculated or received value.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-attributes/gradlew -p libs/bedrock-attributes check
```
