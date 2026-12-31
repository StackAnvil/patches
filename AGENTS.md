# StackAnvil contributor instructions

## Required Lefthook setup

- Use Lefthook as the default Git hook manager for this repository.
- Before other project work, install the dependencies needed by the hooks.
- From the repository root, run `bunx --no-install lefthook install`.
- Run `bunx --no-install lefthook validate` and `bunx --no-install lefthook check-install` successfully.
- Make sure that Git's effective hook directory contains executable Lefthook hooks, including every configured commit hook.
- If hooks are missing, outdated, disabled, or fail installation checks, refuse all other project work.
- While blocked, only perform the setup and diagnostics needed to install and verify the hooks.
- Never bypass hooks with `--no-verify`, `-n`, environment variables, or configuration changes.
- Let the hooks finish and fix failures before committing or pushing.

This repository stores patch files and the tools that apply them. The generated source checkouts under `.worktrees/` are local Git repositories. Edit and commit there, then export the result back to this repository with `bun run stack rebuild <project>`.

## Patch order and upstream PRs

- Read `patches/<project>/series.json` before changing a stack. Apply `setup`, `upstreamable`, `deferred`, then `downstream` in that order.
- Keep `setup` limited to StackAnvil build identity, dependency routing, and compatibility. Never include it in an upstream PR.
- Give each upstream-sized change one commit and one `.patch` file. Only the first `upstreamable` patch is the north-star PR. It must apply to the pinned upstream base without `setup`.
- Before adding a patch, inspect earlier patches that introduced the affected code or behavior.
- If a change fixes or broadens the same feature, edit its owning patch and make the shared design general.
- Do not leave a later patch that only repairs or generalizes an earlier patch when both form one upstream-sized change.
- Keep changes separate when they are independently reviewable, have different upstream owners, or need different prerequisites.
- After folding a patch into an earlier one, remove its patch file and `series.json` entry. Replay and test the full stack.
- Keep each upstreamable patch's purpose in its commit body. Before creating or updating its upstream PR, add a non-empty `.pr.md` file beside the patch with the same base filename for PR-specific context and testing.
- Include before and after screenshots or short videos only when they show the change directly in the game. Use real game captures with the same input and framing. Label any fixture. Omit terminal screenshots, log images, mockups, and generated illustrations. If the effect is not visible in game or no useful capture is available, describe the result and verification in text.
- Review both captures for private data before upload. Run `bun run pr media --before <file> --after <file>` only on sanitized public copies. Paste the generated comparison into the owning `.pr.md` and preview it with `bun run pr body`. Keep the summary concise and refresh stale evidence before syncing.
- Keep tests, fixtures, test dependencies, and test-only build configuration in the local patch stack. Exclude them from upstream PRs.
- Use the filtered PR checkout for upstream builds and review. Run local regression tests through the full stack separately.
- Mark prerequisites that supply only test configuration with `testOnly: true`. They must not block a production-only PR.
- After upstream merges a feature, remove its local tests when retiring the owning patch. Do not submit a separate test PR.
- Use `deferred` only when another upstream PR already covers the change. Record a non-empty reason with a link to that PR in `series.json`. Never include deferred patches in our upstream PR branches.
- Use `downstream` for StackAnvil-only policy. Record the reason in `series.json` and exclude the patch from upstream PRs.
- Explain non-obvious choices in the patch commit body. The commit body becomes part of the exported patch and helps reviewers maintain it later.
- Do not change an existing patch filename just because its commit hash changes. Its place in `series.json` is the ordering source of truth.

## Commands

```bash
bun install --frozen-lockfile
bun run stack sync <project>
bun run stack edit <project> <patch-file>
# Edit and stage files in .worktrees/<project>.
bun run stack rebuild <project>
bun run stack resolve
bun run pr check <project>
bun run pr deps <project> --patch <patch-file>
bun run pr assign <project>
bun run build <project>
bun run build all
bun run bundle
bun run test:integration
```

If `stack sync` stops at a conflict, resolve it in the generated checkout, stage the files, and run `bun run stack continue <project>`. To discard that apply, run `bun run stack abort <project>`. Add `--pr` to those commands for a conflict in the PR-only checkout. If `stack rebuild` stops during a cherry-pick, resolve and stage the files, then run `stack rebuild` again. When a rebase or merge stops on files under `patches/`, run `bun run stack resolve` instead of editing patch text, then continue the rebase. Do not renumber patches: new patches are named after their subject. See [the patch workflow](docs/patch-workflow.md) before changing a patch stack.

## Repository work

- Keep StackAnvil integrations NetherNet-only. Never reintroduce RakNet connections, discovery, status queries, capture, replay, or fallbacks.
- Preserve upstream RakNet classes and unchanged compatibility copies. Submit changes to upstream RakNet code through an upstream PR.
- Route ordinary Bedrock `host[:port]` addresses through HTTP NetherNet. Use NetherNet for LAN discovery, capture, replay, and test fixtures.
- Use `net.pistonmaster.stackanvil` for StackAnvil-owned Java packages. Preserve each upstream project's package names in upstream patches. Never introduce `com.enderdash` packages.
- Use Bun, TypeScript, and Effect for the stack tooling. Keep the command behavior clear from the CLI and avoid shell-specific behavior.
- Use Conventional Commit messages in the form `<type>(<scope>): <description>`. Add a body for non-trivial changes. Do not bypass Git hooks or Lefthook.
- Do not create a branch unless the user explicitly asks for one.
- Run `bun run check` after tooling changes. Add targeted tests for behavior that could lose patch work or change PR contents.
- Always export patches through the shared exporter with `git format-patch --binary --full-index --zero-commit --no-signature --no-stat`. Keep full blob object IDs independent of `core.abbrev` and repository size. Rebuilds must migrate older metadata to this format and expand legacy index abbreviations without changing the source changes or commit messages.
- Keep `targets.json` dependencies in build order. A downstream build must resolve the StackAnvil JARs that the same run built.
- The Foundry companion in `mods/foundry-companion` is StackAnvil-owned Fabric mod source, not a patch target. It talks to Bedrock Foundry only through its documented CLI JSON contract. `bun run build all` builds it after the add-on, and every client bundle and release includes it.
- CubeConverter is a pinned upstream dependency in `cubeconverter.json`. Never push to `AlexProgrammerDE/CubeConverter`'s `main` branch without the user's explicit permission. Make changes on a feature branch and open a PR against `main`. If StackAnvil needs the change before merge, temporarily pin the branch's full commit SHA and source archive SHA-256. After merge, repin to the merged commit on `main`. See [the development guide](docs/development.md#update-cubeconverter).
- ViaFabricPlus is a pinned upstream dependency in `viafabricplus.json`, not a patch target. Verify its Jenkins build, commit, JAR, API JAR, and Maven POM checksums before building the Bedrock add-on.
- libdatachannel-java comes from an immutable release of [StackAnvil/libdatachannel-java](https://github.com/StackAnvil/libdatachannel-java), pinned with checksums in `libdatachannel.json`. It is not a patch target. Change its native patches in that repository and follow its `STACKANVIL.md` to release and repin.
- For Bedrock development, read [the Bedrock source guide](docs/bedrock-development-sources.md). Start with metadata for the target protocol and its explicit enum values. Compare matching beta/preview schemas when values are missing or disputed. Verify numeric mappings against implementation or captures; enum values can differ from Cereal variant indexes.
- Port a Bedrock feature only when the target Bedrock version has that feature. Use versioned evidence to establish its behavior, then reproduce that behavior on Java. Do not change a sound, caption, UI, or other result merely because a Java equivalent seems more fitting. Record the evidence in the patch commit body or `.pr.md`.
- Before you start the native client or a lab server, run `bun run lab leases`. If another session holds it, wait for it or test without it; never stop a process that your session did not start. Do not pick fixed ports or displays for test servers; the lab and integration commands lease them.
- Use `bun run lab` and `bun run capture` for local Bedrock and Java tests. Keep their virtual display and zero volume defaults. Desktop input requires an explicit `--allow-focus`. Follow [the capture lab guide](docs/capture-lab.md). Keep credentials, raw flows, original captures, and JVM dumps private. Publish only reviewed, sanitized comparisons.
- If BedrockOnLinux refuses to launch with "Unsafe graphics session", check the system journal before you acknowledge it. Confirm that the boot in which the game last ran ended with an orderly shutdown, and that no recent boot logged a GPU hang, such as an NVIDIA Xid, "GPU has fallen off the bus", an i915 GPU hang, or a CPU lockup. If both checks pass, run `bedrock-on-linux doctor --acknowledge-gpu-crash` yourself and record the evidence in your report. If either check fails or the logs are incomplete, stop and ask the user. Never use `BOL_ALLOW_UNSAFE_GPU`.
- Do not commit `.worktrees/`, `.stackanvil/`, `dist/`, downloaded servers, credentials, or traffic captures.
- Treat the patches repository as GPL-3.0-or-later tooling. Keep upstream projects' license and copyright notices in generated source and builds.

## UI lint policy

- The site runs `@shadcn/lint` through the root `.oxlintrc.json`. Run `bun run site:check` after site changes and fix every error.
- Style site elements with classes and tokens from `site/src/styles/app.css`. Do not use raw palette colors, arbitrary values, or inline styles. Pass dynamic values as CSS custom properties, such as `style={{ "--index": index }}`, and use them in the stylesheet.
- Do not use arbitrary variants (`[&>li]:mt-0`) or the important modifier (`mt-0!`).
- Every lint exception needs a reason comment. `test/ui-lint-exceptions.test.ts` fails when the shadcn exception counts in `.oxlintrc.json` grow. Lower its baseline when you remove one.
- The lint rules cannot see CSS `@apply`. The same test counts arbitrary values and raw palette colors inside `@apply` in `site/src/styles/app.css`; these counts may only go down too.

## Reverse engineering

- Use REA for binary inspection, decompilation, and runtime evidence. Ghidra or other analysis providers must run through REA. The one exception is a whole-program REA checkpoint that you [build in stages](docs/rea-staged-checkpoint.md).
- Use `bun run rea` and the shared helpers in `native/rea-controls/` for repository-owned artifact verification and comparison controls. Follow the [REA workflow](docs/bedrock-development-sources.md#analyze-a-native-artifact-with-rea).
- Select game builds by version from `rea-artifacts.json` with `bun run rea use`. Reuse the shared REA home instead of importing again. Look up earlier Evidence with `bun run rea find`; `rea analyze` reuses a stored run of the same function.
- Before you analyze an address or feature, run `bun run rea find --va VA` or `bun run rea find --text TEXT`. They search stored runs, `rea-notes.json`, and addresses cited in `docs/` and `patches/`.
- When you establish what a native function does, record it with `bun run rea note`. Give it a name when you are confident of its role, and commit the note with the change that uses it.
- Do not open a whole Bedrock executable in the REA MCP server. Trace single functions with `bun run rea analyze`. Use `bun run rea decompile` when you need callees, globals, or cross references; it keeps the whole-program analysis in a shared REA checkpoint.
- Do not read, execute, import, or depend on PistonDecompiler files. This includes its scripts, modules, Python environments, caches, and generated analysis. Do not use it as a fallback.
- Use original versioned game artifacts and preserve complete REA Evidence with artifact hashes. Re-establish older PistonDecompiler findings with REA before using them to justify a change.
- Keep comparison harnesses and their dependencies independent of PistonDecompiler. Use these controls to supplement REA evidence, and state their supplied inputs and execution limits.

## Documentation

- Write for a reader's current task: installation, development, patch maintenance, testing, or troubleshooting.
- Keep one source for each fact. Link to it instead of repeating it across the coverage page, feature guides, and patch notes.
- Keep `docs/bedrock-coverage.md` as a short current-status reference. Replace outdated status when behavior changes. Do not append a chronological change ledger.
- Keep `.pr.md` files focused on purpose, design constraints, validation, and remaining limits. Put enduring implementation rationale in the owning patch's commit body or code comments.
- Keep experiment transcripts, addresses, raw outputs, and repeated validation runs in private `.stackanvil/research/` artifacts. Keep released change history in Git and release notes.
- Remove obsolete prose instead of moving it into another tracked archive. Git preserves earlier revisions.
- Follow the task-based approach in [Paper's docs](https://docs.papermc.io/) and [Purpur's docs](https://purpurmc.org/docs/). Do not document every development step.

## Tests

- Add a test for a concrete failure risk or regression. State the observable behavior in its name.
- Favor packet-to-state, resource selection, inventory reconciliation, patch recovery, and other boundaries where a defect affects users or loses work.
- Keep native comparison fixtures for behavior that depends on Bedrock rendering, input, or timing. A unit test does not establish native parity.
- Do not add tests solely to increase coverage, count tests, or exercise every helper. There is no coverage quota.
- Remove tests that only restate constants, getters, source text, or the implementation's branch structure. Keep assertions on strings when the string is an observable protocol, parser, or rendering result.
- Prefer one representative boundary test over duplicate checks at every layer. Keep separate cases only when they catch distinct failures.
- Use small, explicit fixtures. Do not generate large expected outputs from the same algorithm under test.
- Run checks appropriate to the change. Do not add redundant tests for mechanical renames or documentation edits.
- Apply Google's guidance on [behavior tests](https://testing.googleblog.com/2014/04/testing-on-toilet-test-behaviors-not.html), [change detectors](https://testing.googleblog.com/2015/01/testing-on-toilet-change-detector-tests.html), and [coverage](https://testing.googleblog.com/2020/08/code-coverage-best-practices.html).

## Java conventions

- For new Java files, copy the full license header and package spacing from the pinned upstream project. Preserve third-party credits and original notices on imported files.
- Import Java types instead of using fully qualified class names in code.
- Use PascalCase for Java class names. Preserve the existing package roots.
