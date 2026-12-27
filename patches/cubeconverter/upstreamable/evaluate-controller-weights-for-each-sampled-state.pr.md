<!-- full-pr-body -->
Controller weights could keep part of a track that an override should replace. The viewer also missed changes to the weight made by transition or entry scripts.

`ActorPlayback` now calls `referenceWeight()` for each sampled state. Hosts that evaluate MoLang should keep the initial check to skip inactive controllers, implement this hook and remove any second blend of the completed pose. The viewer shows that migration.

I inspected the controller and transition fields with REA and tested both 1.10.0 and 1.21.0 controllers in Bedrock 1.26.70.3. All 1,076 visible checks for weights, ordering and poses agreed with the browser viewer. Four markers were hidden. For a half crossfade between offsets of 8 and 16, the outgoing and incoming states read weights of 0.5 and 1. Both blend modes produced 10.

The regression tests cover inactive references, nested controllers, per-state crossfade weights and overrides. The Gradle suite, API compatibility check and browser tests passed.

Created with GPT-6.3-Astra in Codex.
