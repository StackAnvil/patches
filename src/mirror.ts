import { existsSync } from "node:fs";
import { mkdir, rename, rm } from "node:fs/promises";
import { join, resolve } from "node:path";
import { Effect } from "effect";
import { root, type Target } from "./model.ts";
import { gitCommand, scratchEnvironment } from "./process.ts";

/** Hooks run this code too, so ignore the repository that Git points them at. */
const git = (args: string[], cwd: string) => gitCommand(args, cwd, scratchEnvironment());

/**
 * Every T3 worktree of this repository used to clone each upstream from GitHub on its first
 * stack sync. The mirror lives in the repository's common Git directory, which all of its
 * worktrees share, and generated checkouts borrow its objects through Git alternates.
 * Never delete a mirror while checkouts use it; they would lose their history.
 */
const mirrorDirectory = Effect.fn("mirrorDirectory")(function* (upstream: string) {
  const common = yield* git(["rev-parse", "--path-format=absolute", "--git-common-dir"], root).pipe(
    Effect.orElseSucceed(() => ""),
  );
  if (!common) return undefined;
  return join(resolve(common), "stackanvil", "mirrors", `${upstream.replaceAll("/", "__")}.git`);
});

const hasCommit = (dir: string, sha: string) =>
  git(["cat-file", "-e", `${sha}^{commit}`], dir).pipe(
    Effect.as(true),
    Effect.orElseSucceed(() => false),
  );

/**
 * Returns a bare mirror of the target's upstream that contains its pinned base, creating or
 * updating it first. Returns undefined outside a Git repository or when the mirror cannot be
 * prepared, so callers fall back to cloning from GitHub.
 */
export const upstreamMirror = Effect.fn("upstreamMirror")(function* (
  target: Pick<Target, "upstream" | "baseSha">,
) {
  const url = `https://github.com/${target.upstream}.git`;
  const dir = yield* mirrorDirectory(target.upstream);
  if (!dir) return undefined;
  if (!existsSync(dir)) {
    // Clone beside the final path and rename, so a concurrent session never sees a partial mirror.
    const temporary = `${dir}.tmp-${process.pid}`;
    yield* Effect.promise(() => mkdir(join(dir, ".."), { recursive: true }));
    yield* Effect.promise(() => rm(temporary, { recursive: true, force: true }));
    const cloned = yield* git(["clone", "-q", "--bare", url, temporary], root).pipe(
      Effect.flatMap(() => git(["config", "gc.pruneExpire", "never"], temporary)),
      Effect.as(true),
      Effect.orElseSucceed(() => false),
    );
    // A concurrent session may have renamed its mirror into place first; keep that one.
    if (cloned)
      yield* Effect.tryPromise({ try: () => rename(temporary, dir), catch: () => "exists" }).pipe(
        Effect.ignore,
      );
    yield* Effect.promise(() => rm(temporary, { recursive: true, force: true }));
    if (!existsSync(dir)) return undefined;
  }
  if (!(yield* hasCommit(dir, target.baseSha)))
    // Another session may fetch at the same time. A failed fetch only costs network later.
    yield* git(["fetch", "-q", url, "+refs/heads/*:refs/heads/*"], dir).pipe(Effect.ignore);
  return (yield* hasCommit(dir, target.baseSha)) ? dir : undefined;
});
