# Contributing to StackAnvil

For a short overview, start with the [StackAnvil contributing guide](https://stackanvil.pistonmaster.net/contributing/).

Thanks for helping. A clear bug report, a build result, or a small patch all help us move a feature toward upstream.

## Choose a patch group

Use `setup` for StackAnvil build identity, dependency routing, and compatibility. Add a change to `upstreamable` when it can become a focused upstream PR. Use `deferred` when another contributor already has an upstream PR for the same work. Record that PR and the reason in `series.json`. Use `downstream` for policies that apply only to StackAnvil.

Each upstreamable patch must apply after the upstreamable patches before it. The first one must apply to clean upstream without `setup`. Do not put unrelated changes in one patch.

## Port Bedrock behavior

Before you port a feature, confirm that the target Bedrock version has it. Record what a native Bedrock client or server does, with versioned evidence in the patch commit body or `.pr.md`. The [Bedrock source guide](docs/bedrock-development-sources.md) lists sources and ways to test behavior.

Use Java events, assets, and UI to reproduce that Bedrock behavior. A Java name that fits an action better does not prove that Bedrock uses a different sound, pitch, caption, or visual result. If a change intentionally departs from Bedrock behavior, describe it as a separate compatibility change, not a Bedrock feature port.

## Edit an existing patch

1. Run `bun install --frozen-lockfile`.
2. Run `bun run stack edit <project> <patch-file>`.
3. Edit the source under `.worktrees/<project>`.
4. Stage the files with `git -C .worktrees/<project> add <paths>`.
5. Run `bun run stack rebuild <project>`.
6. Run `bun run stack sync <project>` and `bun run build <project>`.

The edit command saves later commits under a local backup ref. Rebuild amends your chosen commit, replays later commits, and writes the `.patch` files. If Git reports a conflict, resolve it in the source tree, stage the result, and run `bun run stack rebuild <project>` again. Do not erase `.stackanvil/<project>.json` during a conflict.

If `stack sync` stops during `git am`, resolve and stage the files in `.worktrees/<project>`, then run `bun run stack continue <project>`. To discard that apply, run `bun run stack abort <project>`. For a conflict in the PR-only checkout, add `--pr` to either command. The [patch workflow](docs/patch-workflow.md) explains how these sessions work.

## Rebase or merge patch changes

Patch files do not merge as text: an edit to one patch rewrites blob hashes and hunk positions in later patches. `bun install` configures a merge driver that stops a rebase or merge whenever both sides changed a file under `patches/`. When that happens, run `bun run stack resolve`. It replays both sides' stacks, keeps each side's changes patch by patch, replays the result in `.worktrees/<project>`, exports it, and stages the patch files. Then run `git rebase --continue` or finish the merge. If both sides changed the same lines of one patch, the command stops without changing files and names the patch.

## Add an upstreamable patch

Apply the current series with `bun run stack sync <project>`. Make one commit in its detached source checkout. Use a Conventional Commit subject and a body that explains the change and any choices a future maintainer should know. Then run `bun run stack add <project> upstreamable`. The command takes the patch title and description from that commit, updates the series, and exports the patch. When you edit a commit subject, `stack rebuild` updates its title in `series.json`.

The new file is named after the commit subject, without a number, because `series.json` holds the order. If the project has deferred or downstream patches, `stack add upstreamable` replays the new commit before them and rebuilds the series. If a later commit conflicts during that replay, resolve and stage it in `.worktrees/<project>`, then run `bun run stack rebuild <project>`.

Before opening the first upstreamable patch as a PR, add a Markdown file beside it with the same name and `.pr.md` instead of `.patch`. For example, `upstreamable/0001-cache-converted-resource-packs.pr.md`. Put PR-specific context, review guidance, and testing steps there. The PR body uses the patch commit body for the change summary and appends this Markdown file. The file must contain text; `pr body` and `pr sync` fail if it is missing or empty.

To add a deferred patch, use `bun run stack add <project> deferred --reason "<why another upstream PR covers this change>"`. Include a link to that PR in the reason. Revisit deferred patches when their upstream PRs merge.

For local policy, use `bun run stack add <project> downstream --reason "<why the policy stays local>"`.

Only maintainers run `bun run pr sync <project>`. It force-updates the dedicated `stackanvil/north-star` branch with a lease, then opens or updates one draft upstream PR. Run `bun run pr body <project>` to inspect the proposed text first. Add `--run-id <id>` to link a relevant test artifact run. The PR body is checked before any branch push.

Run `bun run pr check <project>` before proposing the first upstreamable patch. It applies only that patch to the pinned upstream base, without setup, deferred, or downstream patches.

## Report a problem

Include the project, upstream base commit, patch filename, steps to reproduce, expected behavior, and observed behavior. Attach logs with account tokens and session data removed. Use [SECURITY.md](SECURITY.md) for a vulnerability.

## Git hooks

`bun install` installs Lefthook for this checkout and preserves the existing preparation steps.
Run `bun run pre-commit` to run the commit checks manually.
The hooks use the existing project tools. Before pushing, they run the relevant project checks for changed files.
Install cargo-deny 0.20.2 for the pre-push check when `Cargo.toml`, `Cargo.lock`, or `deny.toml` changes.
To check Rust dependencies from the repository root, run `cargo deny --manifest-path native/capture-wayland/Cargo.toml --config deny.toml --locked check`.

## Fuzzing

The `native/capture-wayland/fuzz` crate fuzzes the capture helper's parsers: the PPM pixel reader, Sway IPC replies and window trees, and input service requests.
It needs the pinned nightly toolchain and cargo-fuzz 0.13.2. It is not part of the normal Cargo checks.
The [Fuzz workflow](.github/workflows/fuzz.yml) runs each target for 60 seconds when the helper changes and for 10 minutes every week.

From `native/capture-wayland`, list the targets, run one, and reproduce a failure:

```bash
cargo +nightly-2026-11-01 fuzz list
cargo +nightly-2026-11-01 fuzz run ppm_pixel fuzz/corpus/ppm_pixel fuzz/seeds/ppm_pixel -- -max_total_time=300
cargo +nightly-2026-11-01 fuzz run ppm_pixel fuzz/artifacts/ppm_pixel/<crash-file>
```

The first corpus directory collects new inputs and is not committed. Keep `fuzz/seeds` small.
