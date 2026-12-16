# Skip unsupported mob effects safely

Read the full MobEffect packet before checking the effect ID. If either registry lacks the effect or the translation is missing, leave the entity and its tick state unchanged. Log unsupported additions and updates. Ignore absent removals silently because servers can clear a range of IDs during login.

MegaSMP clears IDs through 38. In an isolated Bedrock 1.26.60.5 loopback test, removing absent ID 38 left Speed active until its own removal. The test injected packets. It establishes only that removal case. Protocol 2259 now maps ID 38 to Freezing.

The local packet tests cover unknown IDs, missing translations, missing Java entries and normal removal. They also check the Java effects produced by the wire IDs observed on BDS 1.26.71.1. The fixture uses the shared test dependencies and JVM test suite in `series.json`.
