# Native held block-use sessions

Bedrock 26.60 retains one start action across a physical use hold.
The previous Java translation sent a start and stop for every use-on-block packet.
It opened a trapdoor where native Bedrock placed a closed neighbor.

Transport the control lifetime and match each local prediction to its concluding Java sequence number.
Prediction format 3 adds sequence-owned air admission to placement, interaction, failure, and the native cursor.
A distinct optional channel negotiates this format.
The existing format-2 channel retains its prior default for older clients.
Native held placement reuses its first world hit, including coordinates outside later target cubes.
The core preserves those coordinates and rejects non-finite values or stale sequence ownership.

Use `Player_Input` for the first attempt and `Simulation_Tick` for repeats.
Start the native session when prediction succeeds. Release, cancellation, and capability withdrawal stop it.
A failed local prediction does not start a session or submit a placement delta.
Clients without the channels keep independent block uses.

Ordinary item use has a separate optional consumption report, paired with its concluding Java sequence. Core consumes each report once and clears it on a skipped sequence or capability withdrawal. Sequence numbering may restart in a new level. The [air-use prediction owner](../deferred/0016-synchronize-glide-rockets-with-auth-input.pr.md) records native cooldown-refusal evidence, inventory behavior, and installed validation.

Native Survival predicts one consumed block for successful local placement.
The current add-on requests only the placement transaction, matching Bedrock 1.26.70.3.
Older clients can still request an air use with the remaining stack.
A fresh block call can run before the strict 200 ms air deadline expires.
Suppressing its air phase does not suppress placement, inventory prediction, or session start.
The last block uses request ID zero and omits the empty use-in-air phase.
Creative placements and ordinary interactions carry no placement delta.
The inventory owns one even legacy ID sequence for placements and other legacy transactions, independently of odd stack requests.
Authoritative responses correct predicted counts without duplicate equipment echoes.
Held-use swings share the target protocol factory with ordinary punches and explicit attacks, including the required hand byte.

A held bridge can use a block as support before its server update arrives. Keep the preceding placement's remainder for the next placement against that block with the same hand, slot and item. Use its block state while the chunk still reports air. A smaller server count wins, and release clears the prediction. This leaves the chunk and authoritative inventory updates intact.

## Evidence and validation

With Linux netem delaying each direction by 32 ms with 8 ms jitter and dropping 5% of packets, native Bedrock 1.26.60.5 crossed 10 blocks while walking and 12 while sprinting. Before the fix, a delayed slot update could send the same item count on successive placements. Repeated Java runs with both the proxy and Bedrock connections impaired crossed four 10-block bridges and four 12-block bridges without a gap or fall. The server measured the blocks and the player's minimum height.

Native 1.26.60.5 and BDS 1.26.60.6 fixtures use protocol 2225.
Fresh Survival fixtures force the native game mode and verify its HUD and inventory predictions.
Earlier captures combined a Creative client default with server Survival consumption and did not establish the Survival inventory format.
A fresh native flags-176 callback dispatches a rejected block use about 27 ms before the previous air deadline.
It emits no second air transaction.
The matching source applies that deadline to the air phase after block dispatch.
Raw journals, screenshots, and proprietary resources remain private.

Physical mouse rotation now retains the initial facing, upper-half state, and closed state in native, direct Java, and ViaProxy fixtures.
Both Java routes consume two items, leaving 62 from 64.
The add-on polls held repeats after input movement, before the next network tick publishes rotation.
Earlier teleport fixtures demonstrate that camera packet order affects authoritative facing.
The implementation accepts server correction instead of forcing an orientation.

Native and direct Java retry a rejected first placement without restarting the held session.
Native and ViaProxy also replace a server-removed trapdoor during the hold.
Direct Java and ViaProxy pause cancellation stop active sessions before physical release.
Exhausting the held stack restores empty-hand interaction with fresh hit coordinates.
Fresh activation uses the existing native outline and does not synthesize the placement-only air phase.

Fresh native and ViaProxy sessions also match repeated rejection followed by rotation.
They activate the existing trapdoor and retain 64 items after each inventory correction.
After a preceding successful hold, both native and ViaProxy instead place a neighbor and consume one item.
Matching session history explains the earlier apparent correction mismatch.
The translator preserves both authoritative outcomes.

All four project builds and the modpack bundle pass.
Core: 2,038 passed, 176 skipped, zero failures or errors.
Add-on: 1,245 passed, 149 skipped, zero failures or errors.
CubeConverter: 21 tests. ViaProxy: four tests. Neither reports failures or errors.
Focused tests cover held state, sequence ownership, cursor validation, air admission, use phases, inventory prediction, and independent request IDs.
A literal legacy wire fixture retains the format-2 default.
Format 3 preserves a suppressed air decision without changing build success.
Current direct and ViaProxy rapid controls verify that a successful early placement keeps its consumption prediction but omits the air packet.

Older cores cannot honor the new admission field.
The add-on retains their legacy channel instead of sending an unsupported payload.
Complete physical-edge sampling, dynamic capability changes, and broader use families still need comparisons.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0091-retain-native-held-block-use-sessions.patch#L6-L70)

## Bucket pickup

I compared Bedrock 1.26.70.3 and Java 26.4.1 on a local protocol 2259
server. A single Survival bucket became a water or lava bucket in the
selected slot. A stack of three empty buckets became two. Both clients
put the filled water bucket in slot 1 with an empty hotbar and slot 9
with a full hotbar.

With all 36 slots occupied, both clients reported only the debit and
requested an inventory refresh. The server dropped one filled bucket.
Java sent the refresh in the same tick. The native recording showed
a 35 ms gap. A Creative pickup kept the empty bucket.
