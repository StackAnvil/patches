# Bedrock Maps

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-maps") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-maps:0.1.0")
}
```

## Choose a map icon

```java
import net.pistonmaster.stackanvil.maps.MapIcons;

class MapIconsExample {
    static void example() {
        MapIcons.Region village = MapIcons.region(17);
    }
}
```

## Host responsibilities

Supply terrain heights and colors to `MapPixels.paint`. Keep server pixels in the sent mask and draw the returned icon region from your texture atlas.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-maps/gradlew -p libs/bedrock-maps check
```
