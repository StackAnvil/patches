Early Bedrock resource-pack traffic can arrive after Java login success but before the Java client acknowledges it. Because the server protocol state still says `LOGIN`, ViaBedrock's omitted-login fallback sends a second login success, which can reach a client already decoding configuration packets.

Advance the server state to `CONFIGURATION` after login success for Java 1.20.2 and newer. Leave the client state pending its acknowledgment, while preserving omitted-login synthesis and the existing `PLAY` transition for older clients.

| Before | After |
| --- | --- |
| ![Two login completions with the server still in LOGIN](https://github.com/user-attachments/assets/99d081c9-0678-4cc8-b6cc-45329b47420b) | ![One login completion with the server in CONFIGURATION](https://github.com/user-attachments/assets/02e02b47-313c-4ef0-84dd-6c187d3acb75) |

The packet fixture sends resource-pack info before Java acknowledges login. ViaBedrock now sends one `LOGIN_FINISHED` and keeps the Java client in `LOGIN` until it acknowledges.

<details>
<summary>Earlier tests and build checks</summary>

- The sequence regression fails before the change because the server state remains `LOGIN`.
- The regression passes after the change for Java 1.20.2 and 26.3.
- It covers early pack traffic, repeated success status, genuinely omitted success, and a pre-configuration Java client.
- The full StackAnvil core build passes, including Checkstyle and 746 tests with zero failures and 19 skips.
- The patch applies to the pinned upstream base without StackAnvil setup.

Pinned upstream does not expose its provided dependencies on the test classpath.
The full stack already supplies that JUnit configuration.
All three standalone sequence tests also pass with an external Gradle init script that supplies that test classpath and JUnit configuration.
The standalone production patch does not depend on StackAnvil build identity or dependency routing.

The rebuilt add-on and ViaProxy pass actual joins and movement controls against strict BDS.
One direct run and two ViaProxy runs reach initialization and spawn.
Each journal contains one Bedrock login success.
Both proxy logs record one translated success and no omitted-login fallback.
All three recorders exit successfully, and the owned server stops.

## Limits

This change targets the duplicate login success caused by early resource-pack traffic.
It does not establish complete configuration, reconfiguration, resource-pack, or platform parity.
Raw captures and account data remain private.

Validation against upstream `da6391a7b8714673331cee1d54b8dc9aae0460e5`:
- `bun run pr check viabedrock --patch 0093-complete-login-before-resource-pack-negotiation.patch` passed; one production commit with five added lines in `JoinPackets.java`.
- `bun run pr build viabedrock --patch 0093-complete-login-before-resource-pack-negotiation.patch` passed on Java 25 with upstream's Java 17 baseline unchanged.
- Ordinary upstream `bash ./gradlew --no-daemon --max-workers=2 --console=plain build checkstyleMain` passed on Java 25 without StackAnvil properties.
- The production-only assertion and `git diff --check` passed. Local regression tests and their configuration are excluded from this PR; no regression tests or native gameplay checks were rerun for this publication.

</details>
