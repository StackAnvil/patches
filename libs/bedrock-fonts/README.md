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
    implementation("net.pistonmaster.stackanvil:bedrock-fonts:0.2.0")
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

Use `BitmapAtlas.image` to reject oversized images before allocating the raster. The host owns glyph selection and drawing.

Choose the font from the active pack stack, cache its coverage and supply a fallback for missing glyphs. The host draws the text.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-fonts/gradlew -p libs/bedrock-fonts check
```
