# Bedrock coverage disposition audit

One disposition for every remaining limit in [the coverage table](bedrock-coverage.md). "Blocked" entries cite the record in that document's blocked section. "Blocked (capture)" entries are blocked on the missing paired native/add-on capture and give the exact comparison recipe needed to close them.

| Area | Remaining limit | Disposition | Evidence or capture |
| --- | --- | --- | --- |
| Protocol 2225 | Tick control (pause, step, time scale) | Blocked | `TickSync` at `0x14f60507a`; no packet ID in protocol 2225, so the server encoding needs the component or a capture. |
| Protocol 2225 | Signed content playback | Blocked | `PLAY_AUDIO_CONTENT` is cancelled; the native path needs `ServerAudioContentRegistry`, `AudioContent::ServerContent::v1_0_0` and the content service. |
| Protocol 2225 | Matchmaking popup | Blocked | `matchmaking_popup` at `0x14f570f9d`; no popup scene host, so `ServerboundMatchmakingCancel` is not exposed. |
| Protocol 2225 | Debug arrow head order, cylinder axis | Blocked | `headLength` `0x14f5ada90`, `headRadius` `0x14f5426f5`, `headSegments` `0x14f5442e8`; native line construction is not isolated. |
| Server content | Seat camera relax smoothing | Blocked | `CameraVehicleSeatOptionsSystem` at `0x1409706dc`; camera preset spring values are not bundled. |
| Server content | Ground dust | Blocked | `GROUND_DUST` is ActorEvent 38, currently dropped; native spawn parameters are unidentified. |
| Server content | Leads on non-`Leashable` Java types | Blocked | `EntityReferenceTracker.isLeashable` allows only `MOB`/`ABSTRACT_BOAT`. |
| Server content | Structure animation/export/include players | Blocked | `StructureBlockPackets.mergeJavaEdit` preserves the Bedrock fields; Java's screen cannot edit them. |
| Server content | Powder-snow climbing/standing | Blocked | `minecraft:can_stand_on_powder_snow` `0x14f5204f3`; actor components never reach the client. |
| Server content | style_id, unopened-form submit, name-tag 140/81, strider/camel steps, FEED, empty skin, cauldron gate | Blocked (capture) | Send each value from a native server and capture the client result: data-driven style screen, settings form open/closed, name-tag distance 140/81, strider and camel steps, FEED after eating, empty-skin character, cauldron version. |
| Player inventory and crafting | Complete workbench/recipe families | Blocked + capture | `crafting.crafting_screen` (`0x14f595da4`) resolves; capture each missing recipe family opening on native and add-on. |
| Player inventory and crafting | Bundle controller input | Blocked | No device or polling source exists in the client. |
| Player inventory and crafting | Search across transfers | Blocked | Search text is a screen-controller field; no transfer reset/retain function identified. |
| Fog and picking | Fluid-fog underwater appearance | Open | Paired capture at `0.50,102.00,0.50` in a copy of the same `waterworld` (noon, clear, first person; native 1280x720, add-on 854x480): native central median `(0,75,163)` and it hides the 5x5 water-column walls; add-on median `(25,70,84)` and it shows them. Water color and start distance do not match. Lava and powder snow still need the capture. |
| Fog and picking | Eye precision, picking order and shapes | Blocked + capture | Transport and 256-box parsing are implemented; capture an armor stand, zombie, boat and multi-box actor pick from the same eye position. |
| Fog and picking | Volumetric and lava-resistance modes | Blocked | `volumetric` `0x14f605434`, `lava_resistance` `0x14f5e6009`; medium selector `0x145383570` returns water/lava/powder/air/weather only, and Java has no volumetric fog path. |
| Fog and picking | End sky sampling | Blocked | End sky load `0x1453484d0-0x14534d318`; fog color sample and flash consumer unidentified. |
| Locator bar | Full HUD replacement | Blocked | The add-on resolves `hud.exp_progress_bar_and_hotbar`; no full HUD scene host. |
| Locator bar | Pixel comparison | Blocked (capture) | Capture the native and add-on locator at 1280×720 with two waypoints; compare background slices, marker pixels and alpha. |
| Custom content | `_to_opaque` LOD, weighted variations, waterlogged carriers, carrier pool, missing assets, Iris baked layers, skewed cubes | Blocked | Each has a blocked entry with native addresses and the Java rendering limit. |
| Mounts and vehicles | Boat/horse trajectories, other seats | Blocked | Java motion with native step heights; travel system and trajectory capture missing. |
| Mounts and vehicles | Adverse networks, live server-driven mounts | Blocked (capture) | Join with 150 ms latency and 5% loss; ride a boat and a horse; record correction/replay counts and visual snaps. |
| Camera | Death activation timing, angles, postures, fluids, portrait, transitions | Blocked (capture) | Die in lava, on land and in the End; record 3 s at 60 fps; compare activation time, tilt, portrait scale and respawn transition. |
| Movement and effects | Full trajectories, pose, readiness, ground state, timing | Blocked (capture) | Run, jump, fall and swim a fixed 10 s route; log server position and compare interpolation and ground state. |
| Lighting | End flash sky direction and sound timing | Blocked (capture) | Kill the dragon; record the flash frames and audio; compare sky direction and sound start/stop. |
| Lighting | Lightmap remap flag and brightening term | Blocked + capture | Builder `0x145aee4c0-0x145aeeba2`, factory `0x146bf1d50-0x146bf1da8`, vtables `0x14f2d0fe0`/`0x14f2ec7f0`; virtual dispatch prevents a static call-site xref. Needs a runtime breakpoint on `0x145aee4c0` in a native debugger, or a capture with brightness 0/50/100 and fancy graphics on/off comparing lightmap corners. |
| Fonts and UI | Complete screens, pack faces, OreUI fallback, viewports | Blocked (capture) | Open the same screen at 1280×720, 1920×1080 and 2560×1440; compare layout and glyph faces. |
| World resources | Pose and audio behavior | Blocked (capture) | Play each cat/sound control; capture the pose and audio start. |
| World resources | Pack-size guard | Blocked | Java/proxy caps: 1 GiB expanded archive, 1 GiB downloads, 4096×4096 images, 1 GiB LRU cache; native has no matching limit and removing the guard risks the heap. |
| Held block placement | Moving repeats and height retries | Blocked (capture) | Place while moving and at the build limit; record request/retry timing on both routes. |
| Death screen | Native screen captures | Blocked (capture) | Capture the native death screen at 1280×720 and compare the OreUI route rendering. |
| Signs | In-game wrapping | Blocked (capture) | Place a sign with text that wraps; compare line breaks and glyph advances. |
| Containers | Subchunk drop control | Blocked (capture) | Fill a chest past the row boundary, close and reopen; record the item drop in both clients. |
| Food use | Broader movement timing | Blocked (capture) | Eat while walking and switching slots; record 5 s at 60 fps and compare animation end and hunger update. |
| Cooking | Unsupported-binding fallback | Blocked (capture) | Open a furnace with an unsupported binding; compare the fallback row layout and item positions. |
| Skins and appearance | Wardrobe/profile/LOD, remote appearances, account flows | Capture + blocked | Persona piece data is absent (blocked); capture a remote persona skin and profile change after the data is supplied. |
| Platforms | Windows and macOS launcher/account/rendering | Blocked (capture) | Run the launcher and a world on both platforms; capture login, account state and first-frame rendering. |

Capture rows require a paired native/add-on artifact; none is stored in this repository. Capture recipes use the same world seed, GUI scale and render distance on both clients.

Every `Blocked (capture)` row needs a licensed native client and the add-on on the private lab display, or a native debugger for the lightmap call site, with the listed scene, seed, GUI scale and render distance. A clean lab run bound ViaProxy on `127.0.0.1:25568` to the `19132` Bedrock server, but the Java quick join still failed: ViaProxy logged `Unexpected packet in HANDSHAKING state` and the client showed `HTTP/1.1 header parser received no bytes`. Direct Connection to a manual ViaProxy on `25565` joined the Java client to the `19132` world and accepted its pack. The scene is still blocked: that world has cheats disabled and no liquid water at spawn. A fresh water server (port `19140`, cheats and operator enabled) started, and the native 1.26.60 client joined it and captured an underwater frame at `0.50,102.00,0.50`. The Java add-on still cannot join: Direct Connection defaults to port `19132`, which the existing lab server owns, and `127.0.0.1:25565` is also held. `wl-copy` plus `Ctrl+V` typed `127.0.0.1:25570` correctly, but the rebuilt ViaProxy then rejected the client handshake with `Unexpected packet in HANDSHAKING state`; the earlier working join used the pre-existing `25565` listener. The fluid-fog pair was obtained without NetherNet: the BDS `waterworld` was copied into the native client's `minecraftWorlds`, and both clients were placed at `0.50,102.00,0.50` (native `/tp` via the clipboard-pasted `@s` selector, add-on through the BDS console FIFO) at noon and clear weather. Native central median `(0,75,163)`, add-on `(25,70,84)`.
