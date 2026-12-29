# bedrock-hud

Track titles, action bars, boss bars and toast transitions, and project locator markers without a renderer.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-hud") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-hud:0.1.0")
}
```

## Start a toast

```java
import net.pistonmaster.stackanvil.hud.ToastQueue;

class HudExample {
    static ToastQueue.Step show(ToastQueue queue, String title, String detail) {
        return queue.add(new ToastQueue.Toast(title, detail));
    }
}
```

## Host responsibilities

Keep a queue per connection. Call `tick()` once per game tick. Apply each non-null step from `add` or `tick` to the current HUD. A null result keeps the current presentation.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-hud/gradlew -p libs/bedrock-hud check
```
