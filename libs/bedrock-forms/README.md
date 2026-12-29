# bedrock-forms

Validate Bedrock form responses and compute default values for custom forms.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-forms") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-forms:0.5.0")
}
```

## Read the default answer for a toggle

```java
import com.google.gson.JsonParser;
import net.pistonmaster.stackanvil.forms.ServerForms;

class FormExample {
    static String defaults() {
        var form = JsonParser.parseString("""
                {"type":"custom_form","content":[{"type":"toggle","default":true}]}
                """).getAsJsonObject();
        var values = ServerForms.responseValues(form, null);
        return ServerForms.response(form, values);
    }
}
```

## Host responsibilities

Use `FormDataStore` for server variables and collection updates. Track unacknowledged edits with `FieldEdits` until the matching screen accepts them.

Pass pack files to `DataDrivenScreen` in increasing priority order. Supply the current data store and translation callbacks when resolving a screen.

Pass the form and current values to `FormScene` for initial bindings and normalized input descriptions. Use button ordinals when sending responses.

Initialize `CustomFormState` with the form and its resolved input scene. Apply edits by input index and call `responseValues()` before sending.

The example returns `[true]`. Keep the original form and its request ID. Render labels and controls in your client. Send the serialized response with the request ID, or handle cancellation separately.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-forms/gradlew -p libs/bedrock-forms check
```
