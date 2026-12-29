# Bedrock Skins

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-skins") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-skins:0.4.0")
}
```

## Convert a texture for upload

```java
import java.awt.image.BufferedImage;
import net.pistonmaster.stackanvil.skins.SkinImages;

class SkinImagesExample {
    static void example() {
        var image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = SkinImages.abgrPixels(SkinImages.javaHeadTexture(image));
    }
}
```

## Host responsibilities

Keep one `SkinConfirmations` instance per session. Match the connection object and request ID on confirmation and disconnect.

Compare parsed geometry with `SkinGeometryMatch` when confirming a skin change.

Feed ordered fragments to `SkinTransfer` and keep one `SkinUpdates` queue per connection. Apply the server restrictions and flush snapshots after channel negotiation.

Decode skin images and geometry, then supply the frame dimensions to `SkinFrames`. Upload the selected frame and manage GPU texture lifetimes.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-skins/gradlew -p libs/bedrock-skins check
```
