# bedrock-inventory

Plan inventory transfers and trades and group recipes independently of the protocol client.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-inventory") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-inventory:0.1.0")
}
```

## Split a stack

```java
import net.pistonmaster.stackanvil.inventory.NativeTransferQuantity;

class InventoryExample {
    static int takeHalf(int available) {
        return NativeTransferQuantity.HALF.count(available);
    }
}
```

## Host responsibilities

A stack of five gives three items. Implement `InventoryStack` for your stack type and supply independent copies for planning. Send requests and reconcile the predicted changes with server responses in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-inventory/gradlew -p libs/bedrock-inventory check
```
