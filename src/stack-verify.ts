import { existsSync } from "node:fs";
import { mkdir, mkdtemp, rm } from "node:fs/promises";
import { join, relative } from "node:path";
import { Effect, Record } from "effect";
import { getSeries, getTargets, root, type Target } from "./model.ts";
import { command, gitCommand } from "./process.ts";

// Git exports these to hooks. They would point scratch commands at the repository being pushed.
const repositoryVariables = new Set([
  "GIT_DIR",
  "GIT_WORK_TREE",
  "GIT_INDEX_FILE",
  "GIT_OBJECT_DIRECTORY",
  "GIT_ALTERNATE_OBJECT_DIRECTORIES",
  "GIT_COMMON_DIR",
  "GIT_PREFIX",
]);

const scratchConfig = [
  "user.name=StackAnvil verify",
  "user.email=verify@stackanvil.invalid",
  "commit.gpgSign=false",
  "core.hooksPath=/dev/null",
];

export function scratchEnvironment(): NodeJS.ProcessEnv {
  return Record.fromEntries(
    Record.toEntries(process.env).filter(([name]) => !repositoryVariables.has(name)),
  );
}

/** Runs Git in the scratch repository with the shared Windows long-path setting. */
export const runGit = (args: string[], cwd: string) =>
  Effect.runPromise(gitCommand(args, cwd, scratchEnvironment()));

/** Returns the projects whose committed stack a change to these repository paths can break. */
export function affectedProjects(files: readonly string[], ids: readonly string[]): string[] {
  // A new pinned base changes what every patch applies to.
  if (files.includes("targets.json")) return [...ids];
  const changed = new Set(
    files
      .flatMap((file) => /^patches\/([^/]+)(?:\/|$)/u.exec(file)?.[1] ?? [])
      .filter((id) => ids.includes(id)),
  );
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
  else
    await runGit(
      [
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
  return directory;
}

/** Returns a project's patch files in apply order, as paths inside `repository`. */
export async function seriesFiles(id: string, repository: string): Promise<string[]> {
  const series = await getSeries(id, repository);
  return [
    ...series.setup.map((file) => join("setup", file)),
    ...series.upstreamable.map(({ file }) => join("upstreamable", file)),
    ...series.deferred.map(({ file }) => join("deferred", file)),
  ].map((file) => join(repository, "patches", id, file));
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
export async function verifyStacks(files: readonly string[], revision = "HEAD"): Promise<string[]> {
  const scratchRoot = join(root, ".stackanvil");
  await mkdir(scratchRoot, { recursive: true });
  const scratch = await mkdtemp(join(scratchRoot, "verify-"));
  try {
    // Patch files merge as plain text, so check the committed snapshot, not the working tree.
    const snapshot = await extractSnapshot(revision, scratch, "snapshot");
    const targets = await getTargets(snapshot);
    const failures: string[] = [];
    for (const id of affectedProjects(files, Record.keys(targets))) {
      const target = targets[id];
      if (!target) continue;
      const failed = await replayStack(id, target, snapshot, scratch);
      if (failed)
        failures.push(
          `${id} stops at ${failed}. Run bun run stack sync ${id}, resolve the conflict, then stack continue and stack rebuild.`,
        );
    }
    return failures;
  } finally {
    await removeScratch(scratch);
  }
}
