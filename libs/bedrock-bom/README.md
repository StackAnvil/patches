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
    implementation(platform("net.pistonmaster.stackanvil:bedrock-bom:1.0.0"))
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
      <version>1.0.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

## Verify a release

Set stable versions in [versions.properties](versions.properties). List public dependencies in [dependencies.properties](../dependencies.properties). Use a comma between dependency names.

From the repository root, run `bun run libs check`. It builds the libraries, checks their dependencies and stages local Maven publications. A separate consumer compiles the Java examples and resolves every BOM entry with Gradle metadata and Maven POMs. The consumer uses the published OreUI native resources. CI builds those resources separately for six platforms.

The check rejects dependency cycles and incompatible binary changes against the latest stable BOM. It also checks class references and resolved dependencies for host APIs. The OreUI Minecraft adapter requires the game and is exempt from the host API check.

Run `bun run libs versions` to write `libs/build/releases.properties`. Each development version includes a fingerprint of production files and dependencies. A public dependency change also updates the libraries that expose it. Changes to tests and documentation alone keep the same version. The Maven importer skips versions that already exist.

Review `libs/build/recommendations.txt` before you set versions. A new public API suggests a minor release. A source or binary incompatibility suggests a major release. Other JAR changes suggest a patch release. The report does not publish versions.

Open `libs/build/library-docs/index.html` to search the local catalog. The [published catalog and Java API](https://stackanvil-maven.pistonmaster.net/libraries/) come from the Javadoc archive for the stable BOM.

Pull requests run the standalone matrix for changed libraries and their dependents. Changes to shared build files run the full matrix. A push to main stages all modules. The Maven importer checks the source revision of each new publication against the workflow run.
