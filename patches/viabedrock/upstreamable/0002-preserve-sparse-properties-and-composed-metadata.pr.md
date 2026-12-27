# fix(metadata): preserve sparse properties and composed actor state

## Purpose

Retain the residual metadata corrections after upstream PR #456. PR #327 is closed; this change is no longer deferred to that proposal. Preserve ordinary Java metadata and spawn properties, and keep native picking transport in the following integration.

## Design constraints

Retain transmitted property indices and immutable actor snapshots. Compose partial flags without clearing unrelated state, and preserve native scale and hitbox ownership.

Prerequisites:

- viabedrock/0064-evaluate-named-actor-properties.patch: Land retained native actor state and property evaluation before the metadata residuals.

## Validation and remaining limits

Regression coverage includes `EntityPropertyRenderTest`, `PlayerCrawlingPoseTest`, `EntityPropertyListTest`, `ActorFlagsMappingTest`.

`EntityMetadataRewriterTest` covers the hurt, direction and damage metadata that make hit boats and minecarts wobble. The vanilla minecart animation establishes the damage formula. The boat formula and the first wobble direction have no native capture yet.

A local protocol 2259 server sent a rising charge amount followed by a loaded flag for pillagers and ranged piglins. In the Java client, both mobs drew the crossbow and switched to the ready pose when it loaded. The regression test also covers changes to the charge and loaded flag in either order.

On the same protocol, witches cleared the item-use flag when they finished drinking. The Java client now reports the drinking state only while the witch uses the potion, even when it holds the bottle for another frame.

Physical dimensions use the [shared native scale calculation](0064-evaluate-named-actor-properties.pr.md#validation-and-remaining-limits), including its collapsed-box behavior.

Remote player updates emit their resolved Java pose even without an earlier crawling transition. Name-only updates do not synthesize posture before native flags arrive. The local player retains prediction outside the existing crawling correction. Regressions cover sneak/stand, sparse flag words, other established posture mappings, and local ownership.

A synthetic colored classic-skin peer uses Bedrock 1.26.60.5/BDS 1.26.60.6 on protocol 2225. Native crouches when its sneaking flag changes; the pre-fix direct Java client remains standing. Slim/wide/slim skin replacements isolate posture from texture changes. These controls do not establish movement simulation or complete body rotation.

Rebuilt direct and ViaProxy controls restore crouching and the native foot anchor with identical skin and posture inputs. The combined four-project build passes 3,333 tests with 325 skipped and no failures or errors. Full stack replay, bundle, artifact checksums, and embedded core-class comparisons pass.

Property, pose, scale, and metadata regressions cover selected actors. Full native appearance and interaction parity require separate comparisons.

The [owning patch](0002-preserve-sparse-properties-and-composed-metadata.patch) retains implementation rationale and versioned evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0002-preserve-sparse-properties-and-composed-metadata.patch#L7-L225)
