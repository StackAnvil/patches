# bedrock-blocks

Compute custom block bounds, position-based offsets, material shading and face lighting.

Use `BlockPrimaryGeometry.forState` to look up native shapes by identifier and properties. `FaceCoverage.covers` checks whether neighboring rectangles hide a face.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-blocks") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-blocks:0.3.0")
}
```

## Find the bounds of a lower slab

```java
import java.util.List;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;

class BlockExample {
    static CustomBlockVisual.Box slab() {
        var box = new CustomBlockVisual.Box(0, 0, 0, 1, 0.5, 1);
        var geometry = new NativeBlockGeometry(List.of(box), CustomBlockOffset.NONE);
        return geometry.primaryBoundsAt(0, 64, 0);
    }
}
```

## Host responsibilities

Supply neighboring states and a full-block predicate to `NeighborShapes`. Apply property renames in schema order with `StateUpgrades` and check secondary snow layers with `SecondaryPlant`.

Decode component data and map each block state to its geometry. Supply block coordinates for random offsets. Use the complete list of collision boxes for physics. The primary bounds describe only one box.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-blocks/gradlew -p libs/bedrock-blocks check
```
