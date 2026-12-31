# Bedrock Text

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-text") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-text:0.2.1")
}
```

## Insert translation parameters

```java
import java.util.List;
import net.pistonmaster.stackanvil.text.RawText;

class RawTextExample {
    static void example() {
        String line = RawText.substitute("Hello, %1!", List.of("Alex"));
    }
}
```

## Host responsibilities

Pass a font measurement callback to `StyledText` for wrapping and ellipsis. Use the color array from each formatted run when drawing glyphs.

Supply the language lookup to `RawText.resolve`. For game-specific components, pass your own renderer to `resolveWith`. The library returns the original input on malformed JSON.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-text/gradlew -p libs/bedrock-text check
```
