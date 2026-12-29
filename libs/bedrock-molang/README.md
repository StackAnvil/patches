# bedrock-molang

Read typed packet variables and resolve query values for Bedrock expressions.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-molang") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-molang:0.1.0")
}
```

## Read an animation clock

```java
import net.pistonmaster.stackanvil.molang.QueryContext;
import java.util.List;

class MolangExample {
    static Object lifeTime(float seconds) {
        return QueryContext.evaluate("life_time", null, List.of(), 0, seconds, 0, 0, null);
    }
}
```

## Host responsibilities

Keep each query map immutable during a frame. Use a new map for the next frame. The host supplies the expression engine and function bindings. StackAnvil uses CubeConverter.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-molang/gradlew -p libs/bedrock-molang check
```
