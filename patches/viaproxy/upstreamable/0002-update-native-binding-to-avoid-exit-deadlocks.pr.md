## Native binding

Update the libdatachannel bundle to the version already used by the Bedrock add-on.
The owning patch records the native registry lifetime change and exact source revisions.

The published Java API and native bundle match their advertised Maven SHA-256 checksums.
Callback-overlap, explicit-close, and awaited-close controls pass on Linux with JDK 17 and 25.
The previous bundle hangs during the same callback-overlap control.

The [process regression](../../../src/replay/java/net/pistonmaster/stackanvil/replay/NativeShutdownSelfTest.java) opens a real loopback data channel and exits its JVM while the native callback remains active.
The parent requires a normal exit and verifies that callback overlap occurred.
The full proxy stack and standalone upstream patch build pass.
Transport self-tests and the native process regression pass with the rebuilt proxy.
Its Java API classes and all eight native binaries match the verified Maven artifacts.

An installed Lifeboat attempt stopped before gameplay after an HTTP 503 response.
Cancellation stopped all owned processes normally and retained the artifact receipts.
A retry recorded 20.65 seconds after gameplay readiness with matching staged artifact hashes.
The journal contains 3,755 complete frames, and normal cleanup retained both artifact receipts.
Cancellation before gameplay readiness also stopped all owned processes after the native backend connected.

The saved Lifeboat view remains obscured by large geometry.
These checks establish recording and shutdown behavior; visual spawn compatibility remains open.

These checks establish selected Linux lifecycle behavior.
Windows, macOS, and broader networking and native gameplay parity require separate validation.

## NetherNet session close

NetherNet 2.0.0.CR4-20261001 keeps a client channel open when its peer connection fails after the handshake. ViaProxy then leaves the Java player in a frozen world until the Java client's keepalive times out about 30 seconds later.

NetherNet closes these channels since its 2026-10-18 change "Close NetherNet channels with the reason their connection ended", and fires `TransportDisconnectReason.CONNECTION_LOST` for a failed ICE path. This updates to 2.0.0.CR6-20261030.131938-23, the build the ViaFabricPlus Bedrock add-on already ships, with the same libdatachannel 0.24.6.0-20261029 bundle.

Evidence: against a public BDS server whose shared UDP port answers some ICE consent checks with STUN 401, a CR4 session logged `juice: Lost connectivity`. The player then stayed connected with no traffic until the 30 second keepalive timeout. An upstream NetherNet loopback test that cuts the only ICE path closes the CR6 channel with `CONNECTION_LOST` once consent expires.

Remaining limit: libjuice still fails the selected pair on one STUN 401, so these sessions still end. They now end right away with a disconnect.

[Native binding versions and callback tests](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viaproxy/upstreamable/0002-update-native-binding-to-avoid-exit-deadlocks.patch#L6-L22)
