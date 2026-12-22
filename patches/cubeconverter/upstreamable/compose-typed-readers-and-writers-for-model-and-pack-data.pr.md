## Example

A declaration can now describe both directions of a JSON conversion.

```java
JsonCodec<UseModifiers> modifiers = JsonCodec.object(
    field("movement_modifier", FLOAT, UseModifiers::movementModifier).defaulted(1F),
    field("emit_vibrations", BOOLEAN, UseModifiers::emitVibrations).defaulted(true),
    field("use_duration", FLOAT, UseModifiers::useDuration).optional(),
    UseModifiers::new
);
```

A missing field uses its default. An explicit JSON null goes to the field decoder. For mutable values such as vectors, `defaultFrom` creates a fresh value for each object.

## Compatibility

Existing entry points still work. Callers can pass a file name to a decoder to identify a bad field or array element. Some readers now reject malformed values earlier, including fractional integers and vectors with the wrong length. The Java item exporter keeps unknown properties from imported models.

## Verification

Run `./gradlew :test :vv-json:test` with `BEDROCK_SAMPLES` set to a local Mojang sample pack checkout. I used v1.21.80.3 and v1.26.70.3. The tests cover both Gson variants, nested errors, defaults, MoLang expression types, texture selection and round trips.

The TeaVM build passed, along with all 24 demo unit tests and 24 browser tests.
