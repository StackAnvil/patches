# Patch workflow and Paper research

StackAnvil keeps one ordered patch series per upstream repository. The source checkout under `.worktrees/<project>` is a disposable Git repository; the `.patch` files and `series.json` in this repository are the saved work. This design comes from Paper's patch workflow, adapted for normal upstream Git repositories and a single upstream PR at a time.

Use `viabedrock` for all stack and PR commands that affect ViaBedrock or its Fabric add-on. Edit the add-on under `.worktrees/viabedrock/viafabricplus/`. Keep both parts of one feature in the same commit and patch. Keep independently useful APIs in separate patches.

Run `bun run build viafabricplus-bedrock` to build the add-on. It embeds the core JAR from the same checkout and build. The `fabric` section in `targets.json` defines the module task and reviewers.

The first `stack sync` of a project in any worktree creates a bare mirror of its upstream under the repository's common Git directory, `.git/stackanvil/mirrors/`. Later checkouts in every worktree borrow its objects through Git alternates, so a new worktree does not clone the upstream from GitHub again. Do not delete a mirror while checkouts use it.

## Inspect changes to the combined source

Use a full clone of the patches repository. Run these commands from its root.

```bash
bun run changestack backfill all
git -C .stackanvil/changestack/viabedrock.git log --first-parent --oneline main
git -C .stackanvil/changestack/viabedrock.git diff main^ main
```

Replace `all` with a project ID to replay one project. The first run fetches pinned upstream commits. Each bare repository stores the combined source after each change on the first-parent history of `HEAD`. If a merge brings in the published history through a second parent, replay follows the published commits up to that merge and resumes from the merged tree. The commit message records the patches commit and upstream pin. A pin change adds the new upstream commit as a second parent. Other changes that leave the source tree unchanged produce no commit.

Run `bun run changestack sync all` to append changes. If a replay stops, run `backfill` again after you fix the cause. Both commands resume from the last generated commit. Run `bun run changestack verify all` to reconstruct the history from the start and compare commit IDs without moving any branch.

Two historical stacks need corrections. For ViaBedrock at `5a089b48`, replay uses the inventory patch's test dependencies, as confirmed by `b702f8c6`. For the add-on at `c368b973`, replay uses the corrected server status patch from `7d40b30b`. ViaFabricPlus and the separate add-on history each end at their last tracked stack. Later add-on changes appear in the ViaBedrock history.

### Publish source histories

Create the five empty repositories named in the [sync workflow](../.github/workflows/changestack.yml) under the same owner. Disable Actions in each destination before publishing. The source trees contain upstream workflows.

Install a private GitHub App on only those five repositories. Grant write access to Contents and Workflows. In the patches repository, save the client ID as the Actions variable `CHANGESTACK_CLIENT_ID`. In the App credentials, create a workload federation policy for GitHub Actions. Select `StackAnvil/patches`, `.github/workflows/changestack.yml`, and the `main` branch. Allow only `push` and `workflow_dispatch` events. Each job requests a short-lived token for its destination repository.

Run **Sync source histories** on `main` to check all five histories. Subsequent pushes to `main` resume from each published tip. The workflow checks each changed active tree against a separate stack checkout before it pushes. It never force-pushes.

## What Paper does today

Paper's [current contribution guide](https://github.com/PaperMC/Paper/blob/main/CONTRIBUTING.md) separates patches into `sources`, `resources`, and `features`. Source and resource patches change individual Minecraft files. Feature patches are larger commits that can span files. Contributors run `./gradlew applyPatches`, edit the generated checkout, then run `./gradlew rebuildPatches`. To edit an older feature, they amend or autosquash into its commit, replay later commits, and rebuild the patch files. Paper asks for patch notes in commit bodies when a future maintainer will need the reasoning.

In [paperweight's feature apply task](https://github.com/PaperMC/paperweight/blob/main/paperweight-core/src/main/kotlin/io/papermc/paperweight/core/tasks/patching/ApplyFeaturePatches.kt), Git starts from a generated base commit and applies feature patches with three-way merge support. A failed apply leaves Git's recovery state in place and reports how to finish. Its [rebuild task](https://github.com/PaperMC/paperweight/blob/main/paperweight-lib/src/main/kotlin/io/papermc/paperweight/tasks/RebuildGitPatches.kt) exports commits with `git format-patch`. It also avoids showing patch-file changes that only reflect generated header differences.

## How the older scripts worked

The [PaperSpigot 1.8.8 apply script](https://github.com/PaperMC/Paper-archive/blob/ver/1.8.8/applyPatches.sh) reset generated API and server repositories to their upstream branches, then ran `git am --3way` over numbered patch files. On conflict, it left the apply unfinished and told the contributor to repair it and rebuild. The [matching rebuild script](https://github.com/PaperMC/Paper-archive/blob/ver/1.8.8/rebuildPatches.sh) ran `git format-patch` from the upstream base, staged the patch directory, and filtered header-only changes. The [1.12.2 scripts](https://github.com/PaperMC/Paper-archive/tree/ver/1.12.2/scripts) added whitespace-tolerant apply, a Windows command-length workaround, and a partial save path during an unfinished apply. The [1.12.2 contribution guide](https://github.com/PaperMC/Paper-archive/blob/ver/1.12.2/CONTRIBUTING.md) described interactive rebase and fixup commits for editing a patch in the middle of a series.

## What StackAnvil uses

| Paper idea                                   | StackAnvil behavior                                                                                                                                                                                                                                                                                       |
| -------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Generated checkout with one commit per patch | `bun run stack sync <project>` applies the ordered series into `.worktrees/<project>`.                                                                                                                                                                                                                    |
| Rebuild patches from commits                 | `bun run stack rebuild <project>` exports every series commit to its existing filename.                                                                                                                                                                                                                   |
| Edit an earlier patch and replay later ones  | `bun run stack edit <project> <patch-file>` saves a backup ref and resets to that commit. `stack rebuild` amends it and cherry-picks later commits. `stack abort` discards the edit.                                                                                                                      |
| Keep generated metadata out of review noise  | Exports use full blob hashes, a zero commit hash, no Git version footer, and no diffstats. Rebuilds migrate older patches to this format.                                                                                                                                                                 |
| Keep failed apply state for repair           | `stack sync` saves an apply session. Resolve and stage a conflict, then run `stack continue`. Run `stack abort` to discard the failed apply.                                                                                                                                                              |
| Patch notes in commit messages               | Put the purpose and maintenance details in the commit body. They remain in the exported patch and become the PR change summary. `stack add` requires a body, and `stack rebuild` keeps the series title aligned with the commit subject.                                                                  |
| Block a push that breaks a stack             | Before a push, Lefthook runs `bun run stack verify --java` for changed patches, series files, and target pins. It replays affected stacks and their dependencies from `HEAD` in disposable checkouts. Gradle compiles the code, runs tests, and runs Checkstyle where configured. |
| Merge concurrent stack edits                 | Not in Paper. When a rebase or merge stops on `patches/`, `bun run stack resolve` replays base, ours, and theirs, merges the series by entry and each patch by its change, and replays the result in the checkout.                                                                                         |
| Independently test an upstreamable patch     | `bun run pr check <project>` applies the first patch to clean upstream. Add `--patch <file>` to check another patch.                                                                                                                                                                                      |

StackAnvil keeps `setup`, `upstreamable`, `deferred`, and `downstream` separate in `series.json`. Full builds apply them in that order. Setup prepares StackAnvil builds. Upstreamable patches can become focused PRs. Deferred patches track work that another contributor already owns upstream, with a reason and PR link for each entry. Downstream patches record why a policy applies only to StackAnvil. The PR checkout applies the first upstreamable patch to the pinned upstream base.
PR preparation excludes test sources, fixtures, test dependencies, and test-only Gradle configuration.
The saved patches and full-stack checkouts retain these local tests.
After upstream merges a feature, remove its local tests when retiring the owning patch.
Do not submit those tests as a separate upstream PR.
The exact patch filenames and order come from `series.json`; rebuilding does not renumber them.
`stack add` names a new file after its commit subject, without a number, and never replaces an existing file. Older files keep their numbers. A shared counter made parallel sessions take the same number and renumber their patches when they landed.
`stack add upstreamable` replays the new commit before deferred and downstream patches. To add a local policy, run `bun run stack add <project> downstream --reason "<why the policy stays local>"`.
`stack rebuild` creates the file for a new series entry, so no placeholder file is needed.
If two groups use the same filename, name the patch as `<group>/<patch-file>` in `stack edit`.
`stack rebuild` matches commits to `series.json` entries by position. It stops without changing patch files when a commit subject differs from its entry, except for the patch under edit.

Both `stack add` and `stack rebuild` export with `git format-patch --binary --full-index --zero-commit --no-signature --no-stat`.
Full blob object IDs keep new and changed exports stable as the object store grows or `core.abbrev` changes.
Use the shared exporter for every export path. Do not rely on Git's default abbreviation length.
Rebuilds expand legacy abbreviated blob hashes and migrate older patches to the same format.
The zero commit hash prevents header changes when earlier patches change.
Exports omit the Git version footer and diffstats to reduce noise in GitHub commit diffs.
Author details, commit messages, binary changes, and full blob hashes remain in the saved patches.
Changes to blob hashes and hunk positions still appear when earlier patches change the affected source files.

Paper's per-file source and resource patches solve the problem of editing decompiled Minecraft code. Our patch targets use existing Git repositories, so they do not need that layer. We also apply patches one at a time instead of building a large `git am` argument list. This keeps conflict recovery tied to one explicit `series.json` entry and avoids the older Windows command-length issue. We do not add Paper-specific source markers to upstream code.

## Daily commands

```bash
bun run stack sync viabedrock
bun run stack edit viabedrock 0001-cache-converted-resource-packs.patch
# Edit and stage files in .worktrees/viabedrock.
bun run stack rebuild viabedrock
bun run pr check viabedrock
bun run build viabedrock
```

Write a short summary in the `.pr.md` beside the patch. Include the observable result and any test limits. To use the file as the complete description without the default introduction, put `<!-- full-pr-body -->` on the first line.

Media is optional. Only include real game screenshots or clips that show the change directly. Capture the same scene on the pinned base and with the isolated patch. Label any fixture. If the result is only visible in logs, tests, or packet traces, summarize it in text. Omit terminal screenshots, mockups, and generated images.

Review both files and remove private information. The following command uploads the two files publicly through StackAnvil and prints Markdown. Use two PNG or JPEG screenshots or two MP4 clips.

```bash
bun run pr media --before before.png --after after.png
```

Paste the output into the patch's `.pr.md`. Describe each screenshot in its alt text. Keep the table layout or the video headings and blank lines. Preview the result with `bun run pr body <project>`. A comparison also makes this file the complete description. The tool appends any requested build links. Refresh the captures when the visible result changes.

To open another upstreamable patch as a separate PR, select its filename with `--patch`. The selected patch must apply alone to the pinned upstream base. The tool uses a separate checkout and fork branch for each patch. It checks for one PR commit before it pushes. Without `--patch`, or with the first patch's filename, the commands use the north-star checkout, branch, and PR.

```bash
bun run pr check viabedrock --patch 0085-resolve-server-effects-relative-to-their-actor.patch
bun run pr body viabedrock --patch 0085-resolve-server-effects-relative-to-their-actor.patch
bun run pr sync viabedrock --patch 0085-resolve-server-effects-relative-to-their-actor.patch
```

A successful `pr check` proves that the selected PR patch applies without setup.
Use `pr build` to build that patch with the upstream build configuration.
Run the excluded regression tests through the full stack separately.
Identify the validation scope in the PR notes.
PR builds select the target JDK from `targets.json`, just like full builds.
Set `STACKANVIL_JAVA_<version>` to select an installed JDK explicitly.
Preparation stops if filtering leaves no production changes.
For projects that keep tests local, conflict recovery and publication reject tests reintroduced into the PR checkout.
When a patch edits an upstream Gradle test block, PR preparation keeps the upstream block and drops only the edit.
Nearby production changes keep that block as context.
If a production Gradle change still has no context after test exclusion, keep the upstream test configuration next to it or move the change away from it.

If a patch requires an API from another unmerged patch, record that dependency in its `upstreamable` entry:

```json
{
  "file": "0001-use-shared-http-signaling-for-bds-connections.patch",
  "title": "fix(bedrock): use shared HTTP signaling for BDS connections",
  "prerequisites": [
    {
      "project": "viabedrock",
      "patch": "0090-accept-bds-http-capability-responses.patch",
      "reason": "Use the shared HTTP signaling and self-signed identity API from ViaBedrock core."
    }
  ]
}
```

The prerequisite file must exist in the named project's upstreamable directory.
`bun run pr deps <project> --patch <file>` blames the lines that a patch changes or uses as context, lists the earlier patches that own them, and compares the list with the declared prerequisites. It cannot see API dependencies; `pr build` finds those.
Full builds still apply the complete local stacks.
If the selected patch has production prerequisites, PR preparation stops before it resets a checkout.
Set `testOnly: true` on a prerequisite that supplies only local test configuration.
PR preparation excludes that configuration, so this prerequisite does not block the PR.

After the required API reaches the pinned upstream base or dependency, remove the resolved prerequisite. Then run both `pr check` and `pr build`. A local build against StackAnvil artifacts does not establish standalone upstream compatibility.

Keep shared runtime APIs before their feature consumers. Keep account state and catalog writes in the appearance feature. Keep scene evaluation separate from form and inventory presentation. A semantic filename change must also update the sidecar, series entry, and references. Numeric prefixes do not determine patch order.

Use the same `--patch` option with `pr build` and `pr assign`. If a selected patch conflicts with upstream, use `bun run stack continue <project> --pr --patch <file>` after you resolve and stage the conflict. Use `stack abort` with the same options to discard that apply.

## PR assignees and reviewers

`targets.json` lists the default people for each upstream PR. `bun run pr sync <project>` assigns them and requests their reviews on a ready PR. Run `bun run pr assign <project>` to update both without pushing the branch. The tool keeps people added manually and does not request another review from someone who has already reviewed.

| Project                        | Default assignees and reviewers              |
| ------------------------------ | -------------------------------------------- |
| ViaBedrock                     | `RaphiMC` (RK_01), `Exterminate5573`         |
| ViaBedrock with Fabric changes | `RaphiMC`, `Exterminate5573`, `florianreuth` |
| ViaProxy                       | `RaphiMC` (RK_01)                            |

New PRs open ready for review. If you manually convert a PR to a draft, the tool still assigns it and waits to request reviews. After you mark it ready, run `bun run pr assign <project>` or `bun run pr sync <project>`. Add `--patch <file>` to target a standalone PR. Assignment needs upstream triage or write access. Review requests need upstream write access. The command reports actions it could not complete, so an upstream maintainer can finish them.

## Merge concurrent changes to a stack

The `patches/**` merge driver in `.gitattributes` stops a rebase, cherry-pick, or merge on every file under `patches/` that both sides changed, so Git never combines patch text. `bun install` configures the driver as `merge.stackanvil-stack.driver`. Then run `bun run stack resolve [project...]`. For each project that both sides changed, the command:

1. Applies the base, ours, and theirs stacks in a scratch clone.
2. Merges `series.json` by entry. Each side's additions, removals, group moves, and reorders survive. Changes to the same entry's fields conflict.
3. Chooses each patch's commit. A side whose commit makes the same change as the base, only in a shifted context, counts as unchanged. When both sides changed a patch, theirs is applied to ours with a three-way merge.
4. Replays the merged commits in `.worktrees/<project>` through an edit session, exports the patches, and stages them.

If a replay stops on a conflict, resolve it in the checkout and run `stack rebuild`, then stage `patches/<project>`. If both sides changed the same lines of a patch, or one side removed a patch that the other changed, the command stops before it changes any files.

## Conflict recovery

During `stack sync`, Git may stop in the middle of `git am`. Inspect `git status` in `.worktrees/<project>`, resolve the files, stage them, and run `bun run stack continue <project>`. The tool finishes the stopped patch, then applies the remaining entries. For a PR-only checkout, use `bun run stack continue <project> --pr`. If the attempt should be discarded, use `stack abort` with the same project and optional `--pr`, then run `stack sync` again. Do not delete the apply session by hand. If the base already contains a patch's changes, `git am` adds no commit, and `stack sync` stops and names that patch. Run `stack abort`, then remove or rework the patch.

During `stack rebuild`, a later commit can conflict with an edited earlier patch. Resolve and stage it in the full checkout, then rerun `bun run stack rebuild <project>`. The edit session tracks how many later commits have replayed. Its backup ref keeps the pre-edit stack reachable until the rebuild succeeds and deletes it. To discard an edit, run `bun run stack abort <project>`. It restores the pre-edit stack and discards your uncommitted edits. No patch files change.

If you already finished the stopped `git am` or `git cherry-pick` with Git, `stack continue` and `stack rebuild` detect the new commit and resume after it. If the edited patch already contains all changes from a later commit, `stack rebuild` drops that commit and names it. Remove its patch file and `series.json` entry, then rerun `stack rebuild`.
