# Native held item use

Coordinate food retries and block placement through one client input owner.
Inventory consumption and completion remain server-owned.

Every admitted main-hand air phase records a strict 200 ms monotonic deadline.
Release retains the air deadline, but fresh block dispatch does not wait for it.
Fresh entity admission still waits for that deadline.
A consumed-click call resets the previous mode, path, and core session.
Tick and frame continuation retain that ownership.
Empty-hand rejection also continues from frames, including a fresh press after stack exhaustion.
A suppressed initial air phase keeps untimed block continuation until release.
Frame repeats run after camera input and require an already owned mode.
The queued click establishes initial ownership, so a frame cannot preempt it.
Select food from its transported component, including custom items carried as paper.
A refused first food request retains block continuation while still recording the air deadline.
The first rejected block placement also performs one air use and acquires untimed block continuation.
Java normally stops before that air phase on `FAIL`.
The client permits that first fallback and prevents later air or offhand fallback.
Already admitted air use retains its route after hunger fills or the selected item changes.
Block continuation bypasses the air deadline and cannot fall through to eating.
Offhand fallback cannot take over an owned hold.
Release and screens retire the mode; the connection retains its air deadline until replacement.
Use-key releases also stop the current local cycle through the ordinary game mode. Handle the key update before a repress can erase the release between game ticks. The frame refresh also checks the released state; an already stopped cycle sends no duplicate release.
Missing optional block-use channels do not clear the air-use hold or deadline.

Placement has a separate strict delay: 300 ms before a line is established and 200 ms afterward.
Successful local use restarts it; failed repeats do not.
The frame owner suppresses Java's parallel four-tick path.
A first successful placement records the air deadline when blocks remain and the previous air deadline permits it.
On Bedrock 1.26.70.3 the placement itself consumes the click. The add-on asks core to omit the extra air transaction.
Held placement success does not refresh the air deadline.
Last-block placement and block activation do not create an air deadline.

## Placement selection

For a forward bridge, stand on a solid edge with a block in your main hand. Aim down beyond the edge, hold Use and move forward. Jump after the second block establishes the line. A missed ray can select the exposed side of the supporting block. An existing block or entity hit keeps its normal first interaction.

The survival control starts at (0.5, 221, 0.5) on stone ending at Z=0, facing south with dirt. Native Bedrock 1.26.60.5 places at (0, 220, 1) with pitches of 45°, 55° and 70° and leaves it empty at 44° and 75°. At 65°, press Use at 0 ms, forward at 60 ms and jump at 940 ms. Release jump at 2190 ms, forward at 2300 ms and Use at 2350 ms. Server block checks confirmed ten consecutive dirt blocks on native Bedrock and the Java add-on through ViaProxy with Bedrock 1.26.70.3. At 60° the clients differed on how far they continued, so the timing is approximate.

On a single stone block at the same starting position, aim down 60° and use dirt. Bedrock 1.26.60.5 and the Java add-on placed south at yaw 0°, 30°, 40° and 45°, west at 50°, 60° and 90°, north at 135° and 180°, and east at −45° and −135°. The exact corners favor east, then north or south, then west. At X=0.18, Z=0.5 and yaw 40°, native still chose south at pitches of 60° and 70°. At X=0.5, Z=0.82 and yaw 50°, it still chose west. The first edge the ray crosses gives the wrong side in both cases.

Adjacent build attempts establish a retained direction and next cell.
For a block hit, test the visible ray segment against that cell before dispatching use.
If it intersects, use the retained support and face while keeping the original world hit location.
A failed placement keeps the pending cell; successful placement advances it.
Release, screens, and connection replacement clear this state.
The owning patch records the matching native implementation and float arithmetic.

Trapdoors also retain the first predicted facing, half, and world hit across material changes, temporary item-family changes, correction, and exhaustion.
Apply that orientation only to trapdoors and preserve independent water, power, open state, and material properties.
Returning to a trapdoor restores its snap.
Separate trapdoors and the original support remain valid targets.

Send physical use lifetime and sequence-owned prediction before the concluding Java packet.
Negotiated prediction format 3 carries the result, native cursor, and air admission.
Coordinates can remain outside the selected support cube.
The client retains format 2 for older cores, which cannot honor the new admission field.
Use the active Bedrock connection for native outlines and occlusion, including ViaProxy sessions with a local Java protocol target.
The visible raycast remains unchanged.

For current item metadata, every admitted main-hand air callback records the strict 200 ms deadline before dispatch.
The initial continuation uses active native use or retained stack count and native item predicates, independently of the callback result.
A fresh press rejected by the clock retains block continuation and cannot start air use later during that hold.
The older-core fallback retains its previous behavior when native predicate metadata is absent.

When negotiated, ordinary use also reports its actual local stack consumption before the concluding Java packet. The snapshot compares native item identity and quantity, including an emptied final stack. A cooldown-refused callback reports no consumption. This report does not select the air route or refresh its clock.

## Evidence and validation

Official Bedrock 1.26.60.5 and BDS 1.26.60.6 establish the selected behavior on protocol 2225.
Runtime tracing distinguishes fresh input, admitted air holds, and initially refused food.
It also observes the retained next-cell ray test, advancement, rejection, and clock transition.
First-rejected Stone and trapdoor controls send failed block use, one air use, then immediate frame retries.
Unattached Stone selects the same block continuation.
Successful placement, last-block placement, and trapdoor activation establish the distinct air phases above.

Fresh and refused-food Stone controls place two blocks, then reject a new top hit outside the pending cell.
Re-aiming onto the floor crosses that cell and places a third block through the retained north face.
The cursor keeps its original world location, yielding a negative relative Z coordinate.
Player-collision failures retain the next cell.
Returning to the old aim stops those attempts; a fresh press after release can use the top face.

Nineteen input-state regressions cover ownership, hand/target routing, projectile continuation, initial rejection, clocks, last-stack placement, release, connection reset, and rollover.
Eight path regressions cover native float points, rejection, advancement, all six axes, release, line delays, precision limits, and failed-attempt history.
Five trapdoor regressions cover orientation, materials, independent properties, targets, frozen hits, and ordinary blocks.
Unit cases for all axes do not establish live native parity in every direction.

Installed direct and ViaProxy controls cover the formerly failing Stone cases, re-aiming, rejected placement, and fresh use after release.
First-rejected Stone and trapdoor controls send one native air payload, then immediate simulation retries without consuming items.
Their air fields and fresh/simulation triggers match native, excluding player-coordinate equality.
Both routes also verify unattached block use, first-success air use, last-stack exclusion, and activation without air use.
Rapid controls observe three fresh calls across successful placement, rejection, activation, last-stack placement, and food.
Before the air deadline, successful and rejected block calls still dispatch while their air phase stays suppressed.
Activation leaves air admission available, and the last stack creates no air deadline.
The direct boundary supplement uses the same installed JAR as its full session.
Both routes also retain the six timed/refused-food controls, three earlier hold-mode controls, release/Pause, and eleven food-admission cases.
The [food-use validation](../../viabedrock/deferred/0008-signal-sustained-bedrock-item-use.pr.md) records admission and use-cycle limits.
The earlier four-project build and installed controls predate the projectile admission correction.
Installed JAR checksums match the build.

Earlier trapdoor fixtures cover camera and material changes, cancellation, reconciliation, and specific rejection histories.
Fresh native and proxy sessions match repeated rejection followed by rotation without consumption.
After a preceding successful hold, both can instead place a neighbor and consume one item.

Seventy scoped original admitted-air outcomes match the compiled Java state.
The controls supply component lookup and callback boundaries for original Ender Pearl and ComponentItem predicates.
A complete protocol-2225 journal checks seven registry definitions, including Snowball's constructor default and Wind Charge's network component.
Native local-world controls distinguish cooldown retries from a failed initial sword use.
A pearl hold retains air use after selecting Stone. Release permits fresh Stone placement.
A failed sword hold suppresses a newly selected pearl but permits later Stone placement.

Installed direct and ViaProxy controls suppress an early fresh wind hold, admit an uninterrupted pearl-to-wind hold, and repeat pearl attempts through cooldown. They retain 64 Stone during a pearl hold and throw no pearl after a failed sword hold. Fresh Stone placement, food-to-Stone, and block-to-food retain their independent routes.

Consumption-report controls cover late acceptance under a declared incoming delay and final pearl/wind-charge removal. Held-item counts agree with BDS after settlement. The [air-use prediction owner](../../viabedrock/deferred/0016-synchronize-glide-rockets-with-auth-input.pr.md) records the native action boundary, exact installed artifact scope, older-client quantity fallback, build results, and remaining limits.

A native bread control releases after half a second and represses after 20 ms. It cancels the first cycle and restarts at the full duration. Earlier Java frame observations saw both key states in one game tick, retained 22 use ticks, and consumed one bread. The configured-key release correction stops that cycle before a repress.

Current direct and ViaProxy clients each complete six food controls in a 120-second recording. Short holds, split holds, rapid pulses, and repressing after a completion match the selected native bread counts and hunger endpoints. Local callback observations verify one ordinary release per active key-up and no consumption during that release. Long controls retain normal consumption. The full add-on build passes 1,416 tests, with 154 skipped, including five software font GPU checks. The complete 44-patch replay matches the build.

## Remaining limits

Live build-height limits, moving placement, and air/entity target dispatch need more native comparisons.

Older clients without consumption reports retain the quantity-publication fallback and its temporary count changes on rejected retries.
Exact release timing, conditional Education predicates, and the original persistent rollback remain unverified.

The native projectile controls use an owned local world with an embedded observer, separate from the existing BDS recordings.
Controls without a debugger confirm the rejected hold, an admitted uninterrupted hold, and a widely separated pair.
The shorter separate-press controls do not consistently admit both projectiles, including a press scheduled after the deadline.
Debugger traces establish the admitted and rejected callback paths, without proving complete physical input timing.
No current native network comparison is claimed from failed NetherNet joins.

Other initial use families, mixed-use state, and complete input phases remain open.
An unchanged stack does not prove repeat-timing parity.
Frame cadence changes retry and instant-food counts, so these controls do not establish equal coordinates or complete scheduling parity.
A native fresh callback dispatches rejected block use about 27 ms before the air deadline, with no second air transaction.
Short native input spans still miss some physical edges and do not establish full edge parity.
Dynamic capability changes and legacy fallback need broader installed controls.
The native 80 ms control has no start/stop callback, so matching endpoints do not establish its initial admission. Exact edge timing and other active-use families still need comparisons.
The original intermittent animation-without-feeding report remains open.

Native shooter release survives Java carriers with no active use cycle. A target 1.26.60.5/protocol 2225 paired visual control shows one round consumed natively versus a drained magazine after translated mouse-up. Explicit shooter metadata owns one main-hand release, scoped to slot and native definition. Regression coverage exercises mouse-up with an inactive Java carrier, duplicate release, replacement ownership and session reset.

The installed fixed build emits exactly one ItemRelease transaction per mouse-up in a public BlasterWars match. Holds of 80, 160 and 600 ms consume one, two and four rounds respectively and stop; ammo remains unchanged on reselect 18 seconds after the final release. The baseline drains all 20 rounds after a 160 ms press with no release. This verifies release lifetime, not native shot cadence or complete input scheduling. Core and add-on suites pass with the release regressions.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0038-predict-held-trapdoor-placement.patch#L6-L288)
