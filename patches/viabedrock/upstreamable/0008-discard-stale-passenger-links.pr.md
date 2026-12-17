Resolve links received before their actors, preserve native player seat priority, and clear passenger membership when links or actors disappear. Remounting removes the passenger from its previous vehicle. A stale unlink cannot clear a newer mount or schedule a local player teleport. A valid local unlink schedules one position correction; repeating it does not resend that correction.

Expose the optional finite native rider vector at metadata 56 without replacing absent anchors with a zero vector. Saved Bedrock 1.26.51.1 protocol 2193 chair captures place the player eye at the vehicle position plus this vector rotated by negative vehicle yaw. Java adapters subtract the passenger eye offset once. Standalone Java clients retain Java attachment placement.

Saved 1.26.51.1 native instruction fixtures cover 160 complete membership-consumer cases, 224 Actor/Mob insertions, constructor flag segments, and four self-mount controls. Core matches 40 resolved membership decisions and 448 insertions across both accepted link roles. Component mutations execute natively. Typed stores, actor lookup, allocation, and notification effects remain declared fixture boundaries. The owning commit records the executable and implementation references.

The canonical 109-patch core stack builds with 2,232 tests passing and 177 optional skips. Main, test, and tool Checkstyle checks pass. The stale-local-unlink regression fails before the guard and passes after it. It also checks valid dismount and duplicate-unlink behavior. Optional native comparison fixtures are separate from the mandatory regression.

A private installed BDS 1.26.60.6 control compares two same-tick kill/spawn/remount sequences with two delayed replacements. Both same-tick replacements receive a BDS detach before any subsequent client request. Both replacements delayed by three ticks retain their rider and accept movement. No client dismount request occurs. This distinguishes server fixture timing from client mount admission; it does not exercise the stale-unlink guard directly.

Native queue retirement differs from core's pending-link retention. Full removal lifetimes, derived vehicle overrides, cycle handling, and mounted-camera rendering remain separate work. These checks do not establish complete native-client trajectory or pixel parity.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0008-discard-stale-passenger-links.patch#L6-L53)
