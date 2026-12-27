# Run automated validation

This guide covers patch health, offline regressions, release evidence, and repeated local resource-pack checks for maintainers.
These checks cover specific contracts and known regressions. They do not establish complete Bedrock parity.

## Inspect patch health

For an offline metadata report, run:

```bash
bun run stack health all --output dist/patch-health.json
```

Start with the first patch in each stack. The summary shows the queue size
and the next action. Review production prerequisites before trying to build
a standalone patch. A later patch that applies cleanly does not take the
first patch's place.

The detailed report lists prerequisites and missing PR context. It rejects production prerequisite cycles and prerequisites absent from their project's series. A test-only prerequisite may point to a later patch.
It also verifies the patch subjects, commit bodies, and files through the existing series loader.
The `--output` path must end in `.json`. The command writes a Markdown summary beside it, such as `dist/patch-health.md`.
Without `--output`, the command writes JSON to standard output.

For upstream application checks, run:

```bash
bun run stack health all --upstream --output dist/patch-health.json
bun run stack health cubeconverter --upstream --output dist/cubeconverter-health.json
```

The command clones each selected upstream into a temporary directory. It leaves generated editing checkouts and saved patches untouched.
It performs these checks:

1. Apply each [filtered PR patch](patch-workflow.md) without production prerequisites to the pinned base, independently.
2. Replay the full stack against the pinned base.
3. Identify equivalent upstream commits and verify that their patches reverse cleanly at the inspected tip.
4. Apply independent candidates to the inspected upstream tip.
5. Rehearse the full stack against that tip, omitting equivalent patches.

A failed pinned replay or invalid metadata produces a nonzero exit status.
An upstream replay conflict is advisory because the configured base remains pinned.
Independent application failures appear in the report. They do not establish whether a patch compiles.
Independent checks use the same three-way Git application as `pr check`. After each patch, they reset the temporary source tree and discard the objects that the check wrote, so a later check cannot merge against an earlier patch's result.
Missing PR context remains advisory until a maintainer prepares that PR.

Git patch equivalence detects matching changes. It cannot recognize every upstream rewrite or prove semantic equivalence.
Historical matches that no longer reverse cleanly remain advisory. The upstream rehearsal does not omit those patches.
An existing production prerequisite remains unresolved until a maintainer reviews and removes it.

With `--upstream`, the report also checks each linked GitHub PR once using
the GitHub CLI. If the CLI cannot read a PR, its state is unknown. A closed
PR needs a new deferral decision. For a merged PR, compare the pinned base
and upstream tip before removing any local change. The report never edits
the stack.

The scheduled `patch-health.yml` workflow runs every Monday at 07:23 UTC.
It also accepts manual dispatch. Each run uploads JSON and Markdown reports and adds the Markdown to its job summary.

## Run offline and build checks

Install dependencies first:

```bash
bun install --frozen-lockfile
bun run validate offline
```

The offline profile runs the tooling checks, existing Bun regression tests, and patch metadata checks.
It does not start game clients or contact public game servers.
The existing regression fixtures cover packet journals, disconnect detection, resource-pack changes, and process cleanup.

For the existing build checks, run:

```bash
bun run validate build
```

This profile runs the two north-star application checks, Java probe build, full stack build, ViaProxy startup check, replay self-tests, and modpack creation.
The startup check starts the built ViaProxy and fails if ViaVersion could not load a protocol, such as when ViaVersion and ViaBackwards builds do not match.
It requires the build dependencies from [the development guide](development.md).

The CI workflow runs the offline and build profiles in separate jobs.
Each job uploads its evidence even after a failed check.

## Repeat the local resource-pack checks

Prepare the server, private display tools, Prism account, and verified builds using [the integration guide](development.md#run-join-integration-tests).
Keep the lab display available for the integration suite.
Then run:

```bash
bun run validate lifecycle --cycles 3
```

The default is three cycles. The command accepts one to ten cycles and stops after the first failure.
Each cycle runs the existing plain Java client resource-pack probe through ViaProxy against owned local Bedrock servers.
It checks initial conversion, cache reuse after reconnect, conversion of changed content, and service cleanup.
The suite retains its private display and silent audio defaults. It refuses an occupied lab display.

This profile reuses existing builds and compares their checksums before and after the cycles.
It does not open a public server connection or require a fresh Store sign-in.
It does not cover direct add-on connections, native clients, complete inventory interactions, or persistent-client memory growth.
Each cycle starts fresh processes. Timing results include the complete integration command and are not conversion benchmarks.

## Read validation evidence

The latest report for each profile appears at `dist/validation/<profile>.json` and its adjacent Markdown file.
A separate directory under `dist/validation/` retains each run's report.
Reports record the source revision, dirty state, environment, command arguments, exit codes, durations, and coverage limits.
Successful build and lifecycle runs also record JAR and build-manifest checksums.

Each check starts as `not-run`, then becomes `running`, `passed`, or `failed`.
After a failure, subsequent checks remain `not-run`. An interrupted report retains its unfinished state.
The command writes each JSON update through a temporary file and atomic rename.

Raw command logs remain under `.stackanvil/validation/<run-id>/` with private permissions.
Offline and build profiles also print their command output. Lifecycle command output remains private.
Public evidence excludes log contents, account details, screenshots, and packet payloads.
Manual comparisons remain separate evidence and do not become automatic passes.

## Validate a release

From a clean source checkout, run:

```bash
bun run validate release
```

The release profile combines the offline and build profiles. It stops on failure and records the finished artifacts' checksums.
The release workflow uses this profile before publication.

Release preparation requires successful evidence for the exact source revision and artifact set.
It rejects missing checks, changed commands, dirty source, incomplete runs, and mismatched JAR or manifest checksums.
The release includes `validation.json` and `validation.md` beside its downloads.
The CubeConverter build records each supporting library with the SHA-256
checksums of its JAR and POM. Release preparation checks both files against
the validated manifest and publishes the library JARs for Maven. The POMs
stay in the workflow bundle. Players only need the listed client downloads.

Release notes link to the source commit and the workflow run. Match these
to the tag and to the revision in `validation.json` before you retry a
failed publication.

The modpack is rebuilt from the verified client JARs during release preparation.

The download instructions use the modpack's Minecraft and Fabric versions,
the ViaFabricPlus pin and the Bedrock release line from the pinned assets.
Read `patches.md` in the same release for the patch titles, upstream base
commits and reasons for deferring or keeping changes downstream.

The release job compares patch files with the nearest older stable StackAnvil
version in the most recent 100 published releases. A rebase can change a file
without changing behavior. Moving a patch between groups counts as a removal
and an addition. If no earlier version is available, the release includes the
inventory and omits the comparison.

For a manual check, start with the listed client setup and a local server
on the listed Bedrock line. Move an item between your inventory and each
half of a double chest. Reconnect and verify the item counts and slots.
Join again with an unchanged resource pack and check the conversion log
for cache reuse. Record the exact builds, the first failing step and the
expected result with the patch. Keep account data and private captures
out of the report.

Account-based joins and native comparisons remain outside the automatic release gate.
The report names these limits even after every automatic check passes.
