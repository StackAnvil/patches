# json-ui

Parse resolved Bedrock UI scenes, lay out controls and track focus and input.

Load ordered JSON layers with `UiCompiler`, evaluate expressions with `NativeUiExpressions` and preserve control state with `UiRetainedBindings`. The standalone compiler uses standard Gson. The protocol adapter keeps its shaded JSON parser.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    maven("https://jitpack.io") { content { includeGroup("com.github.AlexProgrammerDE.CubeConverter") } }
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeGroup("net.pistonmaster.stackanvil") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:json-ui:1.0.0")
}
```

## Lay out a panel in a 640 × 360 viewport

```java
import java.util.Map;
import java.util.Set;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.UiScene;

class PanelLayout {
    static NativeUiLayout.Box panel() {
        var scene = UiScene.parse("""
                {"format":1,"root":{"type":"panel","name":"content"}}
                """, Set.of());
        var layout = new NativeUiLayout(node -> new NativeUiLayout.Size(0, 0));
        return layout.layout(scene.root(), 640, 360, Map.of());
    }
}
```

## Host responsibilities

Use `CollectionWindow` to combine retained and visible indices. Supply a path check and a parser to `UiDocuments` for each resource layer.

Use `UiFactory` to create exclusive instances and retire them by ID when their animations finish.

Use `UiAnimations` to advance tracks and collect moved and resized controls. Reconcile retained nodes when you replace the scene and dispatch completion events in the host.

Resolve resource-pack declarations and bindings into a format 1 or 2 scene. Register the supported custom renderers. The empty panel needs no content measurements. For labels and images, supply text and sprite metrics. Draw the resulting boxes in your client.

## Run the tests

From the repository root, run

```sh
bash libs/json-ui/gradlew -p libs/json-ui check
```
