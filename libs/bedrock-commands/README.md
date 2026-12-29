# Bedrock Commands

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-commands") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-commands:0.2.0")
}
```

## Check a negated range

```java
import net.pistonmaster.stackanvil.commands.CommandArguments;

class CommandArgumentsExample {
    static void example() {
        boolean accepts = CommandArguments.range("!1..3").contains(4);
    }
}
```

## Host responsibilities

Use `CommandTree` to index nodes by identity, determine which arguments can end an overload and match completion prefixes with or without a namespace.

Pass command text and the starting offset to `targetEnd`. Map invalid offsets to parser errors and filter completion candidates using `shouldSuggest`.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-commands/gradlew -p libs/bedrock-commands check
```
