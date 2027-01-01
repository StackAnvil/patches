import { existsSync } from "node:fs";
import { mkdir, mkdtemp, rm } from "node:fs/promises";
import { join, relative } from "node:path";
import { Effect, Record } from "effect";
import { patchPaths, getSeries, getTargets, root, type Target } from "./model.ts";
import { command, gitCommand, scratchEnvironment } from "./process.ts";
import { checkJavaHeaders } from "./java-headers.ts";
import { prepareJavaChecks, sharedBedrockLibraries } from "./build.ts";
import { buildOrder, buildTargets } from "./dependencies.ts";
import { upstreamMirror } from "./mirror.ts";

const scratchConfig = [
  "user.name=StackAnvil verify",
  "user.email=verify@stackanvil.invalid",
  "commit.gpgSign=false",
  "core.hooksPath=/dev/null",
];

/** Runs Git in the scratch repository with the shared Windows long-path setting. */
export const runGit = (args: string[], cwd: string) =>
  Effect.runPromise(gitCommand(args, cwd, scratchEnvironment()));

/** Returns the projects whose committed stack a change to these repository paths can break. */
export function affectedProjects(files: readonly string[], ids: readonly string[]): string[] {
  // A new pinned base changes what every patch applies to.
  if (
    files.some((file) =>
      ["targets.json", "cubeconverter.json", "cubeconverter.init.gradle"].includes(file),
    )
  )
    return [...ids];
  const changed = new Set(
    files
      .flatMap((file) => /^patches\/([^/]+)(?:\/|$)/u.exec(file)?.[1] ?? [])
      .filter((id) => ids.includes(id)),
  );
  if (
    files.some(
      (file) =>
        /^libs\/[^/]+\.(?:gradle|properties)$/u.test(file) ||
        sharedBedrockLibraries.some((name) => file.startsWith(`libs/${name}/`)),
    )
  ) {
    changed.add("viabedrock");
    changed.add("viaproxy");
  }
  if (files.some((file) => file.startsWith("libs/"))) changed.add("viabedrock");
  return ids.filter((id) => changed.has(id));
}

async function hasCommit(directory: string, sha: string): Promise<boolean> {
  try {
    await runGit(["cat-file", "-e", `${sha}^{commit}`], directory);
    return true;
  } catch {
    return false;
  }
}

export function removeScratch(path: string) {
  // Windows can briefly hold Git handles after a scratch command exits.
  return rm(path, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
}

/** Clones the project into a new scratch directory that holds the pinned base, without a checkout. */
export async function scratchRepository(
  id: string,
  target: Target,
  scratch: string,
  upstream = `https://github.com/${target.upstream}.git`,
): Promise<string> {
  const directory = await mkdtemp(join(scratch, `${id}-`));
  const editing = join(root, ".worktrees", id);
  const config = scratchConfig.flatMap((setting) => ["--config", setting]);
  // Borrow the editing checkout's objects when it has the base, so the check needs no network.
  if (existsSync(join(editing, ".git")) && (await hasCommit(editing, target.baseSha)))
    await runGit(
      ["clone", "-q", "--shared", "--no-checkout", ...config, editing, directory],
      scratch,
    );
  else {
    // The shared upstream mirror holds the base without a network round trip to GitHub.
    const mirror =
      upstream === `https://github.com/${target.upstream}.git`
        ? await Effect.runPromise(upstreamMirror(target))
        : undefined;
    await runGit(
      mirror
        ? ["clone", "-q", "--shared", "--no-checkout", ...config, mirror, directory]
        : [
            "clone",
            "-q",
            "--no-checkout",
            "--single-branch",
            "--branch",
            target.baseBranch,
            ...config,
            upstream,
            directory,
          ],
      scratch,
    );
  }
  return directory;
}

/** Returns a project's patch files in apply order, as paths inside `repository`. */
export async function seriesFiles(id: string, repository: string): Promise<string[]> {
  const series = await getSeries(id, repository);
  return patchPaths(id, series, repository);
}

/**
 * Applies a project's series to its pinned base in a disposable clone.
 * Resolves with the first patch that does not apply, relative to the repository, or undefined.
 */
export async function replayStack(
  id: string,
  target: Target,
  repository: string,
  scratch: string,
  upstream = `https://github.com/${target.upstream}.git`,
  check?: (id: string, dir: string) => Promise<void>,
): Promise<string | undefined> {
  const patches = await seriesFiles(id, repository);
  const directory = await scratchRepository(id, target, scratch, upstream);
  try {
    await runGit(["checkout", "-q", "--detach", target.baseSha], directory);
    for (const patch of patches) {
      try {
        await runGit(["am", "-q", "--3way", "--committer-date-is-author-date", patch], directory);
      } catch {
        return relative(repository, patch);
      }
    }
    await Effect.runPromise(checkJavaHeaders(directory, target.baseSha, id));
    await check?.(id, directory);
    return undefined;
  } finally {
    await removeScratch(directory);
  }
}

/** Extracts `targets.json` and `patches/` as committed at `revision` into `scratch/name`. */
export async function extractSnapshot(
  revision: string,
  scratch: string,
  name: string,
  java = false,
): Promise<string> {
  const snapshot = join(scratch, name);
  await mkdir(snapshot);
  const archiveFile = `${name}.tar`;
  await runGit(
    [
      "archive",
      "--format=tar",
      "-o",
      join(scratch, archiveFile),
      revision,
      "targets.json",
      "patches",
      ...(java
        ? [
            "assets/bedrock",
            "bedrock-assets.json",
            "native/oreui-shaper",
            "libs",
            "cubeconverter.json",
            "cubeconverter.init.gradle",
            "libdatachannel.json",
            "viafabricplus.json",
          ]
        : []),
    ],
    root,
  );
  // Use scratch-relative paths so MSYS2 GNU tar inside Git hooks does not treat C:\ as a remote host.
  await Effect.runPromise(command("tar", ["-xf", archiveFile, "-C", name], scratch));
  return snapshot;
}

/**
 * Replays the stacks that the given paths affect, as committed at `revision`.
 * Resolves with one message per stack that does not apply.
 */
export async function verifyStacks(
  files: readonly string[],
  revision = "HEAD",
  java = false,
): Promise<string[]> {
  const scratchRoot = join(root, ".stackanvil");
  await mkdir(scratchRoot, { recursive: true });
  const scratch = await mkdtemp(join(scratchRoot, "verify-"));
  try {
    // Patch files merge as plain text, so check the committed snapshot, not the working tree.
    const commit = await runGit(["rev-parse", revision], root);
    const snapshot = await extractSnapshot(commit, scratch, "snapshot", java);
    const stacks = await getTargets(snapshot);
    const targets = buildTargets(stacks);
    const failures: string[] = [];
    const affected = affectedProjects(files, Record.keys(stacks));
    const order = java
      ? [
          ...new Set(
            affected.flatMap((id) =>
              buildOrder(targets, stacks[id]?.fabric ? "viafabricplus-bedrock" : id),
            ),
          ),
        ]
      : affected;
    const check = java
      ? await prepareJavaChecks(order, targets, snapshot, commit.slice(0, 8))
      : undefined;
    for (const id of order) {
      const target = stacks[id];
      if (!target) continue;
      const failed = await replayStack(id, target, snapshot, scratch, undefined, check);
      if (failed)
        failures.push(
          `${id} stops at ${failed}. Run bun run stack sync ${id}, resolve the conflict, then stack continue and stack rebuild.`,
        );
      if (failed && java) break;
    }
    return failures;
  } finally {
    await removeScratch(scratch);
  }
}
