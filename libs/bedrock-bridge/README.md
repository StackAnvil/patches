# bedrock-bridge

Encode and decode native form messages.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-bridge") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-bridge:0.1.1")
}
```

## Example

```java
import net.pistonmaster.stackanvil.bridge.FormMessage;

class FormMessageExample {
    static byte[] encode(int protocol, String json) {
        return new FormMessage(1, 42, json).encode(protocol);
    }
}
```

## Host responsibilities

Supply the negotiated protocol. Send one complete payload on `FormMessage.CHANNEL`. For server settings, use `FormMessage.SETTINGS_CHANNEL` and decode with `Channel.SERVER_SETTINGS`. Only settings allow context zero.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-bridge/gradlew -p libs/bedrock-bridge check
```
