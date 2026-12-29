# bedrock-crafting

Search recipe names, order cooking recipes and count how many times a recipe can use shared ingredient stacks.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-crafting") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-crafting:0.4.0")
}
```

## Match a word prefix

```java
import java.nio.charset.StandardCharsets;
import net.pistonmaster.stackanvil.crafting.NativeRecipeSearch;

class CraftingExample {
    static boolean matches(String query, String name) {
        var search = new NativeRecipeSearch(query, NativeRecipeSearch.Mode.PLAYER_WORD_PREFIX);
        return search.matches(() -> name.getBytes(StandardCharsets.UTF_8), () -> new byte[0]);
    }
}
```

## Host responsibilities

Pass candidates in native priority order to `RecipeChoice.select`. Supply a function that counts the available ingredients for the first round.

Use `IngredientAllocation.plan` to reserve quantities across sources before changing any stack.

Use `RecipePlanning.Production` to allocate a shared stock of ingredients across recipes. Supply the counts needed for placement and the amounts each craft consumes.

Provide localized names and choose the search mode for the active screen. For `IngredientRounds`, match stacks to ingredient indices and supply them in priority order. The server decides whether a craft succeeds.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-crafting/gradlew -p libs/bedrock-crafting check
```
