# bedrock-bom

Import this platform to select compatible stable StackAnvil versions. It adds no libraries to the classpath. StackAnvil itself builds the libraries from source.

## Gradle setup

Use Java 25. In `build.gradle.kts`, import the platform once and omit versions on the libraries you use.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeGroup("net.pistonmaster.stackanvil") }
    }
}

dependencies {
    implementation(platform("net.pistonmaster.stackanvil:bedrock-bom:0.1.0"))
    implementation("net.pistonmaster.stackanvil:bedrock-actors")
    implementation("net.pistonmaster.stackanvil:bedrock-animation")
}
```

## Maven setup

Add the same repository URL to your Maven repositories. Import the BOM under `dependencyManagement` and declare the libraries in your project dependencies.

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>net.pistonmaster.stackanvil</groupId>
      <artifactId>bedrock-bom</artifactId>
      <version>0.1.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

## Verify a release

Update [versions.properties](versions.properties) with the stable coordinates before releasing a new BOM. From the repository root, check the catalog and run the standalone checks for each changed library.

```sh
bash libs/bedrock-bom/gradlew -p libs/bedrock-bom check
bash libs/bedrock-actors/gradlew -p libs/bedrock-actors -I "$PWD/libs/standalone.gradle" check
```

CI checks the resolved compile and runtime dependencies and scans compiled classes for host references. The OreUI Minecraft adapter requires the game and is exempt.
