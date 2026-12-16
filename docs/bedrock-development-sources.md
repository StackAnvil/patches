# Bedrock Edition development sources

Use this reference when changing ViaBedrock, the ViaFabricPlus Bedrock add-on, or their data generators. Recheck versions and source branches before using a numeric protocol value.

## Choose the protocol version first

The current StackAnvil ViaBedrock checkout targets Bedrock **1.26.70**, network protocol **2259**. The [protocol compatibility patch](../patches/viabedrock/upstreamable/update-java-26-4-and-bedrock-1-26-70.patch) contains the update. Check `BEDROCK_VERSION_NAME` and `BEDROCK_PROTOCOL_VERSION` in `.worktrees/viabedrock` after syncing the stack.

[Mojang's 1.26.70 release metadata](https://github.com/Mojang/bedrock-protocol-docs/releases/tag/v1.26.70) identifies protocol 2259. Its schema version label is `1.26.70-beta.0`. Use the network protocol number to match evidence. A preview for another protocol provides leads but requires wire checks.

For protocol and enum work:

1. Read the target protocol number from the checked-out ViaBedrock source.
2. Start with Mojang's metadata archive for the target protocol. Use explicit `x-enum-binary-value` values instead of enum declaration order.
3. Compare matching beta/preview schemas and implementation evidence when release metadata omits values or conflicts with captures. A newer preview can target another protocol.
4. Check the enum's wire type and encoding as well as its numeric value. Add a focused encode/decode test when a mapping affects packets we send or receive.
5. Record the game build and network protocol with any capture. Never copy values from another protocol into the target implementation without matching evidence.

The [preview `TextProcessingEventOrigin` page](https://mojang.github.io/bedrock-protocol-docs/1.26.60-preview.25/types/text-processing-event-origin/) shows a concrete enum renumbering in its **All builds** changelog. Use the changelog to locate a change, then check the schema for the target build.

Preview and older tables also need wire checks.
The protocol 2193 actor-event table listed sequential values that contradict BDS and the native client.
The [actor-event evidence](../patches/viabedrock/deferred/0001-translate-bedrock-actor-events-to-java-statuses.patch) records that discrepancy.
Keep verified sparse IDs even when a versioned table gives different values.

The generator supplements `MinecraftPacketIds` from packet schemas because that enum omits declared packets, including stonecutter and block-passenger packets.
Schema and enum protocol numbers must match. Conflicting IDs fail generation.

Enum values and Cereal variant indexes are separate wire fields.
`ResourcePackResponse` uses enum values 1 through 4 and variant indexes 0 through 3.
Item stack actions retain unused enum values 7 and 8, which the variant list omits.
Keep these translations in codecs, not generated enums.
`InventorySourceType.Non_Implemented_Feature_TODO` instead uses `Enum-as-Value`: its wire value is 99999, not declaration index 4.
Likewise, no-compression sentinels use all bits at their wire width: 65535 for NetworkSettings and 255 for frame headers.

## Current support

Read [compatibility status](bedrock-coverage.md) for implemented behavior and remaining limits.
Keep feature evidence in its owning patch instead of repeating it in this source index.

## Establish the behavior to port

Confirm that the target Bedrock version has the feature before you implement it. Record what players observe and what the client or server sends. Use versioned protocol documentation, game assets, implementation code, or native captures as evidence. When these sources leave a behavior uncertain, test it in the native game.

Choose Java mechanisms by their final result, not their names. For a sound, compare the audio sample, pitch, volume, and closed caption. Two Java sound events can play the same sample but show different captions. Bedrock can also use one sound name for several actions. Preserve the Bedrock result even when a more specific Java event exists.

Document the evidence and any remaining uncertainty in the patch commit body or `.pr.md`. Treat an intentional departure from Bedrock behavior as a separate compatibility change, not a feature port.

## Mojang protocol reference

These links cover packet shape and protocol behavior. A versioned link is a snapshot. The release index can move as Mojang publishes builds.

| Source                                                                                                                              | Use                                                                                                |
| ----------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- |
| [Latest protocol portal](https://mojang.github.io/bedrock-protocol-docs/)                                                           | Find the newest preview and its network protocol number.                                           |
| [1.26.60 metadata archive](https://github.com/Mojang/bedrock-protocol-docs/releases/download/v1.26.60/metadata.zip)                 | Read packet schemas and explicit enum values for protocol 2225.                                    |
| [Protocol changelog](https://mojang.github.io/bedrock-protocol-docs/changelog/)                                                     | Compare stable and preview builds; inspect **All builds** for preview changes.                     |
| [Protocol schema releases](https://github.com/Mojang/bedrock-protocol-docs/releases)                                                | Get versioned JSON schema archives and their protocol numbers.                                     |
| [Protocol docs repository](https://github.com/Mojang/bedrock-protocol-docs)                                                         | Inspect schema generation and guide sources. Its site is assembled from releases, not only `main`. |
| [Player movement overview](https://mojang.github.io/bedrock-protocol-docs/guides/player-movement-overview/)                         | Understand input frames and movement authority.                                                    |
| [Server-authoritative block breaking](https://mojang.github.io/bedrock-protocol-docs/guides/block-breaking-overview/)               | Trace block actions, predictions, and server corrections.                                          |
| [Player UI container slots](https://mojang.github.io/bedrock-protocol-docs/guides/server-auth-inventory-player-ui-container/)       | Map inventory slots and item stack requests.                                                       |
| [SubChunk request system](https://mojang.github.io/bedrock-protocol-docs/guides/sub-chunk-request-system-v1-18-10/)                 | Understand chunk requests and cache behavior.                                                      |
| [Client cache miss validation](https://mojang.github.io/bedrock-protocol-docs/guides/client-cache-miss-response-packet-validation/) | Check blob response rules and limits.                                                              |
| [NetherNet signaling guide](https://mojang.github.io/bedrock-protocol-docs/guides/nether-net-onboarding-guide/)                     | Understand the signaling transport. Check build support before applying it.                        |

## ViaBedrock and StackAnvil implementation

Read the local generated checkout before changing a patch. The links to `main` help locate upstream code, but the pinned base and applied patches determine this repository's behavior.

| Source                                                                                                                                                          | Use                                                                                                   |
| --------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| [ViaBedrock repository](https://github.com/ViaVersionAddons/ViaBedrock)                                                                                         | Start with its supported features and links to other protocol projects.                               |
| [Protocol constants](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/src/main/java/net/raphimc/viabedrock/protocol/data/ProtocolConstants.java)        | Check the Bedrock game version, protocol number, and Java target.                                     |
| [Clientbound packet IDs](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/src/main/java/net/raphimc/viabedrock/protocol/ClientboundBedrockPackets.java) | Find packet IDs that ViaBedrock receives.                                                             |
| [Serverbound packet IDs](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/src/main/java/net/raphimc/viabedrock/protocol/ServerboundBedrockPackets.java) | Find packet IDs that ViaBedrock sends.                                                                |
| [Bedrock type registry](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/src/main/java/net/raphimc/viabedrock/protocol/types/BedrockTypes.java)         | Locate codecs and their wire types.                                                                   |
| [Data asset sources](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/Data%20Asset%20Sources.md)                                                        | Trace each committed mapping, palette, and generated asset to its origin.                             |
| [Data generator guide](https://github.com/ViaVersionAddons/ViaBedrock/blob/main/generator/README.md)                                                            | Regenerate Bedrock and Java mapping inputs.                                                           |
| [ViaFabricPlus Bedrock add-on](https://github.com/ViaVersionAddons/viafabricplus-bedrock)                                                                       | Check client integration, network hooks, rendering, and account UI.                                   |
| [ViaVersion](https://github.com/ViaVersion/ViaVersion)                                                                                                          | Check the translation API and Java protocol mappings.                                                 |
| [StackAnvil patch workflow](patch-workflow.md)                                                                                                                  | Edit the generated checkout and rebuild the patch series.                                             |
| [Native cooking action reference](native-cooking-actions.md)                                                                                                    | Check verified cooking dispatch, source, quantity, and item-return behavior and its remaining limits. |

For a specific feature, search the local `protocol/packet`, `protocol/types`, and `protocol/data` directories. For maps, skins, login, and resource packs, start with `MapPackets`, `SkinType`, `LoginPackets`, and `ResourcePackPackets`. Some of these files are StackAnvil patches and do not exist on upstream `main`.

## Versioned Windows GDK reference

The community [Windows GDK archive](https://github.com/bubbles-wow/mcbe-gdk-unpack-archive) publishes unpacked packages and standalone executables as release assets.
The [1.26.70.3 release](https://github.com/bubbles-wow/mcbe-gdk-unpack-archive/releases/tag/1.26.70.3) supplies the current client resources.
Its package SHA-256 is `54d6216403d73558e8313b2aae1c43f27098b3348b188e2bc5422ed9d3b8b72e`.

The [1.26.60.5 release](https://github.com/bubbles-wow/mcbe-gdk-unpack-archive/releases/tag/1.26.60.5) is the native reference for comparisons on protocol 2225.
Its package SHA-256 is `a36945ad3b28d762d31d4533168a102294b55e8f88fe2c570485493fb3d15f08`.
Its `Minecraft.Windows.exe` SHA-256 is `988f6a61403b4381aa41e6c66d64cce441b14e561a9b10f647c2758ef3f2672a`.

The [1.26.51.1 release](https://github.com/bubbles-wow/mcbe-gdk-unpack-archive/releases/tag/1.26.51.1) is the native reference for comparisons made before the 1.26.60 update.
Its `Minecraft.Windows.exe` has SHA-256 `537c0aee2e79afbdc94b44b28e00f466ae62bc50e2733d953b430db9dbaa9ee7`.

Build files are release attachments. The Git tags themselves point to README commits.
Use the target release rather than the newest preview, and verify the executable digest before reusing recorded native addresses.
Keep downloaded packages, executables and extracted content in private local research storage.

## Analyze a native artifact with REA

Follow the [reverse-engineering rules](../AGENTS.md#reverse-engineering).
Run the commands from this repository's root.
[`rea-artifacts.json`](../rea-artifacts.json) pins each known game build by version, SHA-256 and source.
Import a pinned build once, then select it by version in any other checkout:

```bash
bun run rea import --artifact /path/to/Minecraft.Windows.exe --version 1.26.60.5
bun run rea use --version 1.26.60.5
bun run rea list
```

Import verifies the checksum and stores one read-only copy in a private shared home.
The home is `$XDG_DATA_HOME/stackanvil/rea/` by default. Set `STACKANVIL_REA_HOME` to use another absolute path.
Keep it outside this repository and outside synced folders, because it holds game binaries.
For an unpinned build, add `--sha256` and `--protocol` to the import.
Each checkout keeps its own selection in `.stackanvil/rea/current.json`, so a selection in one worktree does not change another.
A checkout from before the shared home keeps its own copy under `.stackanvil/rea/`.
Run `bun run rea migrate --checkout PATH` to copy its artifacts, finished analyses and controls into the shared home and select the shared artifact.
The command does not delete the old copy. Remove `.stackanvil/rea/artifacts`, `analyses` and `controls` from that checkout after you check the result.

### Check what is already known

Before you analyze an address, look up earlier work on it:

```bash
bun run rea find --va 0x140e6be40
bun run rea find --text "line measure"
```

`find --va` lists the stored runs that contain the address, the notes for it, and the lines in `docs/` and `patches/` that cite an address inside the same function.
`find --text` searches notes, those cited lines and every stored `pseudocode.c`. Add `--limit N` to change the 25-result cap.
Cited lines carry no game version. Confirm a cited address against Evidence for the selected build before you rely on it.

When you establish what a function does, record it for the selected version:

```bash
bun run rea note --va 0x140e6be40 --name UIFont_measureLine \
  --summary "Sums glyph advances times the font factor and returns ceilf(sum * scale)" \
  --evidence ev_... --source docs/bedrock-coverage-audit.md
```

Notes live in [`rea-notes.json`](../rea-notes.json). Commit them with the change that relies on them.
A second `note` for the same version and address updates the fields you pass and keeps the others.
Names may use letters, digits, underscores and `::`, so the same name can label the function in Ghidra.
`analyze` and `decompile` list the notes for every address that their pseudocode cites under `names`.

### Trace a string to its code

Do not open a whole Bedrock executable in the REA MCP server.
Its Ghidra provider must finish analyzing the complete image before it answers, which takes hours.
Use `bun run rea decompile` for whole-program context, because it keeps that analysis in a checkpoint.
To find a function, analyze one exception-table span:

1. Find the string's file offset, for example with `grep -boa`, and convert it to a VA with the section table from `bun run rea inspect`.
2. Run `bun run rea refs --va VA` to list instructions that may reference it.
3. Run `bun run rea function --va CANDIDATE` to find the containing function from the exception table.
4. Run `bun run rea analyze --va FUNCTION` to decompile that function.

Reference candidates are byte patterns, not validated instructions. Confirm each one in the decompiled function.

Each analysis extracts one AMD64 exception-table span and runs REA with Ghidra at the original address.
Set `GHIDRA_INSTALL_DIR` to an existing Ghidra installation.
Set `REA_CLI` to an existing REA executable, or let the command use its pinned package.
The command does not install an analysis provider or change MCP configuration.

Each run keeps the full Evidence, source identity and stderr in a fresh directory under `analyses/<sha256>/` in the shared home.
`analyze` returns an earlier run that covers the same function instead of running REA again, and reports `"reused": true`.
Pass `--fresh` to analyze again, for example after a REA or Ghidra update.
Each run directory holds `pseudocode.c`, the decompiled code from the Evidence.
Raw slices exclude external tables, globals and callees. Preserve those limits when interpreting pseudocode.
For a leaf without an exception-table entry, supply `--end` explicitly. The output then makes no function-boundary claim.
Use `bun run rea --help` for byte reads, import-slot lookup and tentative reference scans.

REA 7.0 requires Node.js 24.22.1 or newer (or 22.23.4 or newer) and Ghidra 12.2 or newer.
REA 7.0 decompiled the same slices as 6.7.0 with identical pseudocode, so earlier runs stay valid.

### Decompile with whole-program context

`bun run rea decompile --va VA` decompiles one function inside the complete executable.
Callees, globals and cross references then come from Ghidra's full auto-analysis instead of a raw slice.
The first call for a game build imports and analyzes the whole image, then saves a REA Ghidra checkpoint under `ghidra-checkpoints/` in the shared home.
That call runs for hours and needs a large Java heap. REA uses 2 GB unless you set `GHIDRA_HEADLESS_MAXMEM`.
For Minecraft.Windows.exe 1.26.60.5, the single REA run failed at the final save even with a heap of 40 GB.
For a game build of that size, [build the checkpoint in stages](rea-staged-checkpoint.md) instead.
The Ghidra project for that import takes several gigabytes in the temporary directory.
On Linux, `decompile` puts it in `/var/tmp/stackanvil-rea-<uid>`, because Ghidra rejects paths such as `~/.cache` and REA then falls back to `/tmp`, which is often a small RAM disk.
Set `STACKANVIL_REA_TMPDIR` to another disk-backed directory without dot-prefixed path elements to change this.
Start the first build outside an agent session, for example with `systemd-run --user`, so that a restarted agent does not cancel it.
Later calls restore the checkpoint instead of analyzing again.
Several `decompile` calls can use one checkpoint at the same time.
Each call restores the checkpoint into its own Ghidra process, which takes about 30 seconds and 5 GB of memory for Minecraft.Windows.exe.
Memory sets the limit, so the tooling runs one call for each 8 GiB of system memory at a time, 7 on a machine with 64 GB.
Further calls wait for a free slot. Set `STACKANVIL_REA_GHIDRA_SLOTS` to change the limit.
The slots are lock files in `locks/` in the shared home, so the limit applies to all checkouts and agents on the host.
`bun run rea note` writes `rea-notes.json` under a lock, so parallel agents do not lose notes.
Runs are stored beside the slice analyses with the scope `Whole-program Ghidra checkpoint`, and `decompile` reuses a run whose entry range contains the address.

Run `bun run rea names` to apply every note name for the selected version to the checkpoint.
Later `decompile` runs then show those names at call sites. Pass `--va VA` to apply one name.
The command records the names it applied and sends only new or changed names.
Earlier stored runs keep the old names. Pass `--fresh` to `decompile` to see the new ones.

#### Back up the checkpoint

A whole-program checkpoint takes many hours to build, so the tooling keeps copies of it.
Before `decompile` and `names` use a checkpoint, they back up every new checkpoint version to `checkpoint-backups/<key>/` in the shared home.
Each backup is a full copy of the `.gzf` with its `current.json` and the record of applied names.
The tooling keeps the newest 7 versions.
Once a day, it also makes sure that the live `.gzf` still has the SHA-256 in `current.json`.
If the file is different, the command stops before REA uses the checkpoint.

Run `bun run rea backup` to verify and back up all checkpoints immediately.
To restore a damaged checkpoint, stop every REA process, then run `bun run rea restore`.
The command restores the newest backup for the selected target. Pass `--backup NAME` to restore an older one.
It moves the damaged directory to `<key>.replaced-<time>` and does not delete it.
The backups are on the same disk as the checkpoint, so they do not protect against a disk failure.

### Hook the Windows client with Frida

Frida can read arguments and return values in the running Wine client without breakpoints.
Attaching to a running Wine process fails with `the connection is closed`, so load Frida Gadget when Wine starts:

```bash
LD_PRELOAD=$HOME/.local/opt/frida-gadget-17.31.0/frida-gadget.so wine Minecraft.Windows.exe
```

Gadget reads `frida-gadget.config` from the directory of the `.so`. Set `"interaction": { "type": "script", "path": "/absolute/hook.js" }` in that file.
`LD_PRELOAD` also loads Gadget into wineserver and helper processes, so make the script wait for the game image.
Frida does not list PE images that Wine maps. Read the image base from `/proc/self/maps` instead: use the line whose path ends in the executable name and whose file offset is 0.
Convert a REA address to a runtime address as `base + (VA - 0x140000000)`.
Keep hook scripts, logs and captured values private, like other capture output.

For comparison controls, install Python 3.11 or newer and run `bun run rea setup-controls`.
It installs pinned Unicorn, Capstone and NumPy packages under `.stackanvil/tools/rea-controls-venv/`.
The shared [PE reader](../native/rea-controls/pe.py) and [emulation loader](../native/rea-controls/emulation.py) use the selected checksum-pinned artifact.
The installation records the interpreter and package paths in that environment's `environment.json`.
Run a repository Python fixture with `bun run rea control --script .stackanvil/research/your-control.py`.
REA captures the process with a maximum duration of 60 seconds and retains its exit status and cleanup evidence.
A signal-terminated control reports `exitCode: null` and its numeric `signal`, and the CLI fails even if REA supplies code 0.
The original Evidence keeps REA's exit fields unchanged.
Keep target-specific fixtures, binaries and results private. A supplied emulation fixture does not establish game admission or visible parity.

To use the shared helpers from a fixture, add their repository directory to the Python import path:

```python
from pathlib import Path
import sys

sys.path.insert(0, str(Path.cwd() / "native/rea-controls"))
from pe import PE

pe = PE()  # Uses the target snapshot supplied by `bun run rea control`.
```

`PeMachine` in `emulation.py` loads original file-backed pages into Unicorn and zero-fills unbacked section tails.
The fixture supplies memory, entry and stop addresses, instruction limits, and any external-call stubs.
Record those inputs and stubs with each result. The loader does not provide an operating system, game world, or scheduler.
Use REA for disassembly and decompilation. The PE helpers provide bytes and candidate addresses for that analysis.

## Independent protocol implementations

Use these to compare behavior and identify gaps. Match each project's supported protocol before borrowing a packet layout or enum value.

| Source                                                                                                   | Use                                                                                           |
| -------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| [Cloudburst Protocol](https://github.com/CloudburstMC/Protocol)                                          | Compare Java packet models, serializers, and codecs.                                          |
| [Cloudburst Network](https://github.com/CloudburstMC/Network)                                            | Compare RakNet and Bedrock network handling.                                                  |
| [Geyser](https://github.com/GeyserMC/Geyser)                                                             | Compare Bedrock-to-Java translation and data mappings. Its direction differs from ViaBedrock. |
| [gophertunnel](https://github.com/Sandertv/gophertunnel)                                                 | Compare Go packet models, login, and proxy behavior.                                          |
| [PrismarineJS bedrock-protocol](https://github.com/PrismarineJS/bedrock-protocol)                        | Compare JavaScript codecs, authentication, and transport behavior.                            |
| [PrismarineJS minecraft-data](https://github.com/PrismarineJS/minecraft-data/blob/master/doc/bedrock.md) | Inspect versioned protocol schemas and Bedrock data provenance.                               |
| [PMMP BedrockProtocol](https://github.com/pmmp/BedrockProtocol)                                          | Historical cross-check only; PMMP's organization is archived.                                 |

## Assets, add-ons, and world data

These sources describe game content and conversion data. They do not establish network enum values.

| Source                                                                                                                                     | Use                                                                            |
| ------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------ |
| [Mojang Bedrock samples preview branch](https://github.com/Mojang/bedrock-samples/tree/preview)                                            | Inspect current preview resource packs, behavior packs, entities, and schemas. |
| [Minecraft Creator reference, experimental view](https://learn.microsoft.com/en-us/minecraft/creator/?view=minecraft-bedrock-experimental) | Read creator-facing behavior and component documentation.                      |
| [bedrock.dev](https://bedrock.dev/)                                                                                                        | Browse versioned add-on schemas and client content.                            |
| [Bedrock Wiki](https://wiki.bedrock.dev/)                                                                                                  | Get community explanations for resource packs, entities, and server concepts.  |
| [Cloudburst Data](https://github.com/CloudburstMC/Data)                                                                                    | Trace Bedrock palettes, biomes, and runtime item data used by other projects.  |
| [PMMP BedrockData](https://github.com/pmmp/BedrockData)                                                                                    | Compare generated game data; check its age before use.                         |
| [Bedrock block upgrade schema](https://github.com/opencollab-incubator/BedrockBlockUpgradeSchema)                                          | Handle old block states and world data.                                        |
| [Bedrock item upgrade schema](https://github.com/opencollab-incubator/BedrockItemUpgradeSchema)                                            | Handle old saved item data.                                                    |
| [CubeConverter](https://github.com/oryxel1/CubeConverter)                                                                                  | Check resource-pack geometry conversion used by the StackAnvil build.          |

## Reproduce behavior

Use the [official Bedrock Dedicated Server](https://www.minecraft.net/en-us/download/server/bedrock) as a reference implementation. [Cloudburst ProxyPass](https://github.com/CloudburstMC/ProxyPass) can inspect Bedrock traffic. The [StackAnvil development guide](development.md) and [capture lab guide](capture-lab.md) describe local joins, captures, and private artifacts.

Keep credentials, raw flows, screenshots, and JVM dumps in ignored `.stackanvil/` paths. When two references disagree, record the game version, protocol number, packet bytes, and the code path that produced them. Resolve the disagreement with a focused test against a native client or server.
