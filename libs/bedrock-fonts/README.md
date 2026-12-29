# bedrock-fonts

Measure bitmap advances and TrueType metrics, inspect Unicode coverage, and rasterize distance field pages.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-fonts") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-fonts:0.1.0")
}
```

## Check whether a face covers a label

```java
import net.pistonmaster.stackanvil.fonts.UiFontGlyphs;

class FontsExample {
    static boolean supports(byte[] font, String label) {
        return UiFontGlyphs.read(font).supports(label);
    }
}
```

## Host responsibilities

Choose the font from the active pack stack, cache its coverage and supply a fallback for missing glyphs. The host draws the text.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-fonts/gradlew -p libs/bedrock-fonts check
```
