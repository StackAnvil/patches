When a server teleport replaces a pending local chunk-boundary correction, its acknowledgement can leave the prediction wait set indefinitely and freeze subsequent movement. Clear that wait when the current position sync is acknowledged, and compare the exact signed Java teleport ID so stale, duplicate, zero, and wrong-sign acknowledgements cannot complete it.

Keep the latest authoritative teleport separate from a newer local correction. Its acknowledgement still reports HandledTeleport once, but cannot release the newer correction or grant its movement exception. Each new position sync also retires any unused exception from the previous teleport.

| Before | After |
| --- | --- |
| ![The wait persists and both acknowledgments report the teleport](https://github.com/user-attachments/assets/b4d515de-2399-4071-95c8-5fe60b64b189) | ![The wait clears and the duplicate acknowledgment is ignored](https://github.com/user-attachments/assets/79ba488b-8ebb-4be0-98d1-d8ef233ff20e) |

The movement fixture acknowledges a superseded correction, the current server teleport, then the same teleport again. The valid acknowledgment clears the wait and reports `HandledTeleport` once.

<details>
<summary>Earlier tests and build checks</summary>

The target is native Bedrock 1.26.51.1, protocol 2193.
Strict-BDS recordings include server teleports followed by zero-velocity corrections.
These packets can overlap before Java returns its acknowledgment.
The [movement guide](https://mojang.github.io/bedrock-protocol-docs/guides/player-movement-overview/) describes server movement authority and client acknowledgment.
Native captures establish the target packet values; the latest guide describes a newer preview.

Four unit tests cover both replacement orders, wrong-sign IDs, stale IDs, duplicate IDs, and prediction wait state.
They also cover retirement of an earlier position exception.
The full stack builds with the correction handler tests.
This change does not implement movement history replay or vehicle reconciliation.

Validation against pinned upstream main da6391a7b8714673331cee1d54b8dc9aae0460e5:
- Passed: bun run pr check viabedrock --patch 0062-release-prediction-wait-after-server-teleport.patch.
- Passed: bun run pr build viabedrock --patch 0062-release-prediction-wait-after-server-teleport.patch (upstream clean build on Java 25; Java 17 language/toolchain baseline unchanged).
- Main and tool Checkstyle reports contain zero violations. Production-only assertion and git diff --check passed.
- One production commit changes only ClientPlayerEntity.java. Local tests and test configuration are excluded. The saved stack has regression coverage for overlapping teleports and acknowledgement IDs; those tests and native gameplay checks were not rerun for this PR.

</details>
