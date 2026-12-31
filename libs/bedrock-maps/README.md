# Bedrock Maps

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeGroup("net.pistonmaster.stackanvil") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-maps:0.2.1")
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

The map palette uses `bedrock-biomes` for climate colors. Supply the temperature and downfall for each sample.

Supply terrain heights and colors to `MapPixels.paint`. Keep server pixels in the sent mask and draw the returned icon region from your texture atlas.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-maps/gradlew -p libs/bedrock-maps check
```
