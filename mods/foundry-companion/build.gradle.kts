import java.net.URI
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"
}

group = "net.pistonmaster.stackanvil"
version = "0.2.0" + providers.gradleProperty("stackanvilBuildId").map { "-StackAnvil.$it" }.getOrElse("")
description = "Host Bedrock Foundry servers and join them from Minecraft Java Edition."

base {
    archivesName = "stackanvil-foundry-companion"
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

repositories {
    // The StackAnvil build passes its local repository with the pinned ViaFabricPlus and the built ViaBedrock.
    val stackAnvilMavenRepo = providers.gradleProperty("stackanvilMavenRepo")
    if (stackAnvilMavenRepo.isPresent) {
        exclusiveContent {
            forRepository { maven(stackAnvilMavenRepo.get()) { name = "StackAnvilLocal" } }
            filter {
                includeModule("com.viaversion", "viafabricplus")
                includeModule("net.raphimc", "ViaBedrock")
            }
        }
    }
    maven("https://repo.viaversion.com")
    mavenCentral()
}

val minecraftVersion = "26.4.1"
val fabricLoaderVersion = "0.20.1"

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    // Supplied at runtime by ViaFabricPlus and the Bedrock add-on. Only their API types are compiled against.
    compileOnly("com.viaversion:viafabricplus:${providers.gradleProperty("stackanvilViaFabricPlusVersion").get()}") {
        isTransitive = false
    }
    compileOnly("net.raphimc:ViaBedrock:${providers.gradleProperty("stackanvilViaBedrockVersion").get()}") {
        isTransitive = false
    }
    compileOnly("com.viaversion:viaversion-api:5.13.0") { isTransitive = false }

    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 25
}

tasks.processResources {
    val properties = mapOf("version" to project.version, "minecraft" to minecraftVersion, "loader" to fabricLoaderVersion)
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
}

tasks.jar {
    from(rootProject.file("../../LICENSE"))
    manifest.attributes["Implementation-Vendor"] = "StackAnvil"
}

tasks.test {
    useJUnitPlatform()
}

// Keep native downloads out of the game. Verify both releases before expanding any archive.
val foundryVersion = "0.2.0"
val foundryArchives = mapOf(
    "linux-x86_64.tar.gz" to "93de7719baab92a54041627595c435c5c86eabb7ec62223e4516b0f50862e264",
    "windows-x86_64.zip" to "89018851c1ab69b253ceb47ee2f7a15a25ccd3b88fabd37b87a21f927eb575b4"
)
for ((suffix, checksum) in foundryArchives) {
    val name = "bedrock-foundry-$foundryVersion-$suffix"
    val archive = layout.buildDirectory.file("downloads/$name")
    val platform = suffix.substringBefore('-')
    val fetch = tasks.register("fetchFoundry_$platform") {
        inputs.property("sha256", checksum)
        outputs.file(archive)
        doLast {
            val url = URI.create("https://github.com/StackAnvil/BedrockFoundry/releases/download/v$foundryVersion/$name")
            val file = archive.get().asFile
            val bytes = url.toURL().openConnection().apply {
                connectTimeout = 15000
                readTimeout = 60000
            }.getInputStream().use { it.readBytes() }
            check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)) == checksum) {
                "SHA-256 mismatch for $name"
            }
            file.writeBytes(bytes)
        }
    }
    tasks.processResources {
        dependsOn(fetch)
        from(if (platform == "windows") zipTree(archive) else tarTree(resources.gzip(archive))) {
            include("*/bedrock-foundry", "*/bedrock-foundry.exe", "*/LICENSE", "*/THIRD_PARTY_NOTICES.md", "*/third-party-licenses.html")
            includeEmptyDirs = false
            eachFile { path = "stackanvil-foundry/$platform/${file.name}" }
        }
    }
}
