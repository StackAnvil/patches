# bedrock-cooking

Navigate furnace recipes and retain search edits.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-cooking") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-cooking:0.1.0")
}
```

## Example

```java
import net.pistonmaster.stackanvil.cooking.CookingNavigation;

class CookingNavigationExample {
    static int nextTab(int selected) {
        return CookingNavigation.tab(false, 2, 0, 3, selected, 1);
    }
}
```

## Host responsibilities

Supply recipe counts and apply the returned transitions to the furnace screen.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-cooking/gradlew -p libs/bedrock-cooking check
```
