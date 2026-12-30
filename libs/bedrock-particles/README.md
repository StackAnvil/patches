# bedrock-particles

Advance Bedrock emitters and compute particle transforms without a renderer.

Use `ParticleCurves` for interpolation, `ParticleShapes` for sampling, `ParticleTimeline` for lifetime events and `ParticleCollision` for swept collisions. The host supplies expression inputs and candidate boxes.

## Gradle setup

Use Java 25. Add these entries to `build.gradle.kts`.

```kotlin
repositories {
    mavenCentral()
    maven("https://stackanvil-maven.pistonmaster.net/") {
        content { includeModule("net.pistonmaster.stackanvil", "bedrock-particles") }
    }
}

dependencies {
    implementation("net.pistonmaster.stackanvil:bedrock-particles:0.5.0")
}
```

## Check whether a one-shot emitter emits after 50 ms

```java
import net.pistonmaster.stackanvil.particles.EmitterClock;

class ParticleTick {
    static boolean firstTick() {
        var clock = new EmitterClock(EmitterClock.Kind.ONCE, () -> 1.0, () -> 0.0,
                null, null, (age, lifetime, delta) -> {});
        return clock.advance(50_000_000L, false, true, () -> {}, () -> {}, () -> {}).emitting();
    }
}
```

## Host responsibilities

Supply terrain boxes to `ParticleContacts.resolve` and apply the resulting position and velocity before drawing the particle.

Validate component names with `EmitterRates.validate` and supply expression evaluation to each emitter. Use `BillboardFrame` for UV coordinates and velocity facing.

Keep one clock per emitter. Supply elapsed nanoseconds on each tick and durations in seconds. Bind expression variables in the sample callback. Your host evaluates Molang, queries world collisions and draws the particles.

## Run the tests

From the repository root, run

```sh
bash libs/bedrock-particles/gradlew -p libs/bedrock-particles check
```
