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
    implementation("net.pistonmaster.stackanvil:bedrock-inventory:0.4.0")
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

Use `SlotRefresh` to wait for both matching slots and authoritative inventory refreshes.

Use `PendingRequests` to validate and track one batch at a time. Feed authoritative refreshes to `RequestRecovery` after a rejection or timeout.

Use `SlotReconciliation` to apply predictions or roll back unconfirmed slots. Supply the original and predicted snapshots and exclude slots with newer server revisions.

A stack of five gives three items. Implement `InventoryStack` for your stack type and supply independent copies for planning. Send requests and track server revisions in the host.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-inventory/gradlew -p libs/bedrock-inventory check
```
