Select the Java binding and architecture bundle from the same timestamped libdatachannel release in the ViaProxy plugin.
Exclude transitive copies of the binding from the NetherNet transport and architecture bundle.
This keeps the plugin's existing transport and native versions while preventing Gradle from selecting a different Java API.

The StackAnvil build selects its own matching transport and native release in setup.
The [process regression](../../../src/replay/java/net/pistonmaster/stackanvil/replay/NativeShutdownSelfTest.java) tests shutdown while a native callback is active.
That check covers the StackAnvil bundle on Linux. It does not verify the upstream plugin's native binaries on other platforms.

[Native binding versions and callback tests](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viaproxy/upstreamable/0002-update-native-binding-to-avoid-exit-deadlocks.patch#L6-L22)
