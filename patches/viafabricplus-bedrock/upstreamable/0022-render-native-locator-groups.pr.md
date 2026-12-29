## Native locator groups

The add-on now draws the core's locator-group snapshot with accepted textures, ARGB tint, actor binding, and position smoothing.
Native 1.26.51.1 (build 51061372, protocol 2193) captures and draw routine `0x148dc8e60` establish the default layout and projection.
The icon extent is `size * 5 + 2`, including zero and negative sizes.
Height arrows use the camera FOV and fixed geometry. Nearby groups draw over distant groups.
Tests cover bearing, size, FOV, smoothing, and stale-session rejection.
An isolated direct join verifies visible output, accepted textures, and positive, zero, and negative icon sizes.

## Current bearing controls

Bedrock 1.26.60.5 normalizes the complete marker direction before it computes horizontal bearing.
The add-on now uses this float calculation and the camera forward vector.
This preserves native visibility for vertical and near-coincident markers and at a rounded 60-degree boundary.

Three regression tests fail on the previous implementation and pass after the change.
Fifty-five controls execute the original draw instructions with supplied camera vectors and named math-library boundaries.
Installed direct and ViaProxy controls complete eight scripted waypoint phases each.
Packet updates, actual draw submissions, and sixteen foreground measurements agree on marker presence, hiding, boundary placement, and removal.
All 1,079 recorded client projections match the original native bearing controls for their supplied inputs.

These controls establish horizontal visibility for these inputs. They do not establish complete native camera, image, or HUD parity.

## Current player updates

Official Bedrock 1.26.60.5 and BDS 1.26.60.6 provide protocol-2225 controls with a real remote player.
The server sends both `PLAYER_LOCATION` and native locator-group updates.
The group switches from its supplied position to the actor's client position after spawn.
The native observer stays connected while direct and ViaProxy peers join in turn.

Both Java routes display the remote-player marker when facing the observer.
Disabling `playerwaypoints` removes the marker on native and Java clients. Enabling it restores the marker.
Pixel measurements distinguish marker presence, removal, and restoration. They do not establish complete layout or image parity.
The timed Java recordings finish normally, and installed client and proxy hashes match the built artifacts.

The native client also displays a scripted location waypoint beside the player marker.
Removing that waypoint preserves the player marker.
After a dimension change, BDS explicitly hides a scripted waypoint from the other dimension.

These controls do not reproduce the reported missing locator bar.
The original reported server remains unverified.

## Layout, arrows and actor positions

Bedrock 1.26.60.5 draw `0x145745690` derives the layout from the `locator_bar` control rect. The icon extent is `size * 5 + max(0, height - 3)`, which is `size * 5 + 2` for the vanilla 5-unit bar. Arrows measure `(height + 2) x (height - 1)` and sit `height + 0.5` or `height + 1.5` from the bar center. The up arrow draws above the bar and the down arrow below it. Vanilla `hud_screen.json` makes the control 180 units wide in spectator mode and 182 otherwise.

The draw smooths only visible groups and clears the smoothed position of hidden ones, so a group that is shown again starts at its target. A texture path of 1024 bytes or more is skipped. Actor update `0x1425147e0` places a bound marker at the actor's Bedrock position, which is above the Java position for players, boats, falling blocks and TNT. It never reads `PlayerLocation` data, so legacy-only player updates show no marker on native or Java clients.

Before it draws any group, the same draw resolves the four dot images and both arrows at `0x1457457bc..0x14574598e` and returns at `0x145745991` when one stays unresolved. A partial image set therefore leaves the bar background without markers. `LocatorBarImagesTest` covers this gate.

`LocatorBarProjectionTest` and `LocatorBarMotionTest` cover the height-dependent extent, the spectator width, the path limit and the restart after hiding.

Requires the [HUD visibility hooks](0021-apply-server-element-visibility-restrictions.pr.md).

## Authored geometry

Accepted packs can move, resize, hide, or restyle the locator inside the hotbar panel. The resolved rectangle controls the background, marker spacing and size, and height arrows.

The Bedrock 1.26.60.5 draw routine at `0x145745690` reads all four bounds from the HUD control. The native image loader at `0x1400ed150-0x1400ee041` applies the `nineslice_size` and `base_size` fields of `textures/ui/locator_bg.json`. The patch body records the retained REA evidence. The add-on uses the shared layout solver and the dimensions of nine default hotbar slots.

The locator tests cover pack position, size, visibility, authored alpha and background slice changes, the built-in 12x5 `[5, 1, 5, 1]` metadata, uniform and invalid slice forms, spectator state, and the default fallback. The authored control alpha scales the background and marker colors.

A local protocol 2259 fixture sent the same scripted waypoint groups to Bedrock 1.26.70.3 and the add-on. At GUI scale two, the default survival bar and centered markers matched across visibility changes, removal and immediate replacement. A group with a missing texture drew the same checkerboard on both clients. At 1280×720, all 13 marker positions and the 3,624 interior bar pixels matched in each of seven frames. The fixture used fixed waypoints. A second live player and a full HUD replacement remain untested.

## Source-backed UI images

The converter names each UI image with a texture identifier but does not copy it into the Java pack. When no pack provides a requested server UI image, the namespace resource manager converts it from the bundled UI layer and the accepted Bedrock packs nested in the server pack, and attributes it to that server pack. A direct override of the identifier still wins, and local packs cannot supply the accepted sources. Each resource manager generation owns its index and converted images. `BedrockServerUiTexturesTest` covers layer priority, server-pack ownership, direct overrides, unknown identifiers and local packs.

Existing unresolved mappings still fail broad replay rendering checks; these controls establish the source-backed lookup, not complete native appearance.

## Experience gating

Bedrock 1.26.60.5 predicate `0x144b64630` always shows locator groups in Creative. In other modes, including Spectator, it shows them only after 5 s without a level or progress change. The experience bar, or an empty slot in Spectator, takes their place meanwhile. `LocatorBarExperienceTest` covers the first observed change, level-only changes, the FLT_EPSILON threshold and deferred Creative sampling. The predicate also waits 5 s after a HUD controller event that is not yet identified, so the add-on does not model it.

## Upstream prerequisites

- [viafabricplus-bedrock patch](../../viafabricplus-bedrock/upstreamable/0021-apply-server-element-visibility-restrictions.pr.md): Land HUD visibility hooks before integrating locator draws with them.
- [viabedrock patch](../../viabedrock/upstreamable/0095-share-native-ui-programs-and-resources.pr.md): Resolve converted UI texture identifiers from accepted sources.
- [viafabricplus-bedrock patch](0029-share-native-ui-scene-rendering.pr.md): Resolve authored HUD rectangles with the shared native layout solver.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0022-render-native-locator-groups.patch#L6-L113)
