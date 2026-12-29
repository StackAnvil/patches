# bedrock-dialogue

Manage NPC dialogue sessions, validate actions and produce edit and response requests.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-dialogue") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-dialogue:0.1.0")
}
```

## Open an NPC conversation

```java
import net.pistonmaster.stackanvil.dialogue.Dialogue;

class DialogueExample {
    static Dialogue.Session open(Dialogue dialogue) {
        return dialogue.open(42L, 7L, "welcome", "[]");
    }
}
```

## Host responsibilities

Keep one `Dialogue` per connection. Render the returned buttons, confirm external links with the player and send the requests from `respond` or `edit` in order. Match close packets by unique ID.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-dialogue/gradlew -p libs/bedrock-dialogue check
```
