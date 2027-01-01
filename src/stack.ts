import { appendFile, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { existsSync } from "node:fs";
import { basename, dirname, join, relative } from "node:path";
import { Clock, Effect, Schema } from "effect";
import { parseJson, required, encodeJson, encodeIndentedJson } from "./guards.ts";
import {
  assertPrReady,
  getSeries,
  getTarget,
  hasPullRequestLink,
  patchGroups,
  patchPaths,
  relativePatchPaths,
  root,
  type Series,
  type Target,
} from "./model.ts";
import { parsePatchMessage } from "./patch-message.ts";
import { checkJavaHeaders } from "./java-headers.ts";
import { projectPrPatch } from "./pr-patch.ts";
import { git, gitCommand } from "./process.ts";
import { upstreamMirror } from "./mirror.ts";

/** Keeps later Git commands in a managed checkout inside the Windows long-path limit. */
export function configureLongPaths(dir: string) {
  return process.platform === "win32"
    ? git(["config", "core.longpaths", "true"], dir)
    : Effect.undefined;
}

/** A patch stack operation failed. */
// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
export class StackError extends Schema.TaggedError<StackError, { readonly brand: unique symbol }>()(
  "StackError",
  {
    message: Schema.String,
    cause: Schema.optionalKey(Schema.Unknown),
  },
) {}

function stackError(cause: unknown): StackError {
  return StackError.make({
    message: cause instanceof Error ? cause.message : String(cause),
    cause,
  });
}

const EditSessionSchema = Schema.Struct({
  patchIndex: Schema.Finite,
  remaining: Schema.String.pipe(Schema.Array, Schema.mutable),
  applied: Schema.Finite,
  backupRef: Schema.String,
  dropped: Schema.String.pipe(Schema.Array, Schema.mutable, Schema.optionalKey),
});
interface EditSession {
  patchIndex: number;
  remaining: string[];
  applied: number;
  backupRef: string;
  /** Subjects of later commits whose changes the edited patch already contains. */
  dropped?: string[] | undefined;
}

const ApplySessionSchema = Schema.Struct({
  baseSha: Schema.String,
  patches: Schema.String.pipe(Schema.Array, Schema.mutable),
  nextIndex: Schema.Finite,
  prPatch: Schema.optionalKey(Schema.String),
});
interface ApplySession {
  baseSha: string;
  patches: string[];
  nextIndex: number;
  prPatch?: string | undefined;
}

export const workdir = (id: string, mode = "full") =>
  join(root, ".worktrees", mode === "full" ? id : `${id}-${mode}`);
const sessionPath = (id: string) => join(root, ".stackanvil", `${id}.json`);
const applySessionPath = (id: string, mode: string) =>
  join(root, ".stackanvil", `${id}-${mode}-apply.json`);
const syncedRef = (mode: string) => `refs/stackanvil/last-synced-${mode}`;

export function prMode(patchFile?: string): string {
  if (!patchFile) return "pr";
  if (!/^[a-zA-Z0-9][a-zA-Z0-9._-]*\.patch$/u.test(patchFile)) {
    throw new Error(`Invalid patch filename: ${patchFile}`);
  }
  return `pr-${patchFile.slice(0, -".patch".length)}`;
}

function seriesPaths(id: string, series: Series, mode: "full" | "pr", patchFile?: string) {
  return mode === "pr"
    ? (patchFile
        ? series.upstreamable.filter(({ file }) => file === patchFile)
        : series.upstreamable.slice(0, 1)
      ).map(({ file }) => join(root, "patches", id, "upstreamable", file))
    : patchPaths(id, series);
}

const applyPatch = Effect.fn("applyPatch")(function* (args: string[], dir: string, patch: string) {
  const committer = yield* git(["var", "GIT_COMMITTER_IDENT"], dir).pipe(
    Effect.orElseSucceed(() => ""),
  );
  if (committer) return yield* git(args, dir);

  const text = yield* Effect.promise(() => readFile(patch, "utf8"));
  const author = /^From: (.+) <([^<>]+)>$/mu.exec(text);
  if (!author) return yield* StackError.make({ message: `Patch has no author identity: ${patch}` });
  return yield* gitCommand(args, dir, {
    ...process.env,
    GIT_COMMITTER_NAME: author[1],
    GIT_COMMITTER_EMAIL: author[2],
  });
});

const applyRemaining = Effect.fn("applyRemaining")(function* (
  id: string,
  dir: string,
  path: string,
  mode: "full" | "pr",
  modeKey: string,
  session: ApplySession,
  patchFile?: string,
) {
  const recoveryCommand = `bun run stack continue ${id}${mode === "pr" ? " --pr" : ""}${patchFile ? ` --patch ${patchFile}` : ""}`;
  for (const [index, file] of session.patches.entries()) {
    if (index < session.nextIndex) continue;
    const patch = session.prPatch ?? file;
    yield* applyPatch(["am", "--3way", "--committer-date-is-author-date", patch], dir, patch).pipe(
      Effect.mapError((cause) =>
        StackError.make({
          message: `${cause.message}\nPatch apply stopped at ${patch}. Resolve the conflict in ${dir}, stage the result, then run ${recoveryCommand}.`,
          cause,
        }),
      ),
    );
    // With --3way, git am skips a patch whose changes the base already has and still succeeds.
    const applied = yield* commitIds(dir, session.baseSha);
    if (applied.length !== index + 1)
      return yield* StackError.make({
        message: `${relative(root, file)} added no commit because the base already contains its changes. Run ${abortCommand(id, mode, patchFile)}, then remove the patch and its series.json entry or rework it against the base.`,
      });
    session.nextIndex = index + 1;
    yield* Effect.promise(() => writeFile(path, encodeIndentedJson(session)));
  }
  yield* git(["update-ref", syncedRef(modeKey), "HEAD"], dir);
  yield* Effect.promise(() => rm(path));
  if (mode === "pr")
    yield* checkJavaHeaders(dir, session.baseSha, id).pipe(Effect.mapError(stackError));
  return dir;
});

export const cloneIfMissing = Effect.fn("cloneIfMissing")(function* (
  id: string,
  target: Target,
  mode: string,
) {
  const dir = workdir(id, mode);
  if (!existsSync(join(dir, ".git"))) {
    yield* Effect.promise(() => mkdir(join(root, ".worktrees"), { recursive: true }));
    const mirror = yield* upstreamMirror(target);
    yield* git(
      [
        "clone",
        ...(process.platform === "win32" ? ["--config", "core.longpaths=true"] : []),
        ...(mirror ? ["--reference", mirror] : []),
        `https://github.com/${target.upstream}.git`,
        dir,
      ],
      root,
    );
  }
  // Older add-on checkouts still point at the standalone repository.
  if (id === "viafabricplus-bedrock" && target.upstream === "ViaVersionAddons/ViaBedrock") {
    const origin = yield* git(["remote", "get-url", "origin"], dir);
    if (origin === "https://github.com/ViaVersionAddons/viafabricplus-bedrock.git")
      yield* git(["remote", "set-url", "origin", `https://github.com/${target.upstream}.git`], dir);
  }
  // Checkouts cloned before this fix still need the setting stored in their own config.
  yield* configureLongPaths(dir);
  // Generated checkouts are separate repositories, so the root .gitignore does not apply here.
  const exclude = join(dir, ".git", "info", "exclude");
  const rules = yield* Effect.promise(() => readFile(exclude, "utf8"));
  if (!rules.split(/\r?\n/u).includes("/logs/")) {
    yield* Effect.promise(() => appendFile(exclude, `${rules.endsWith("\n") ? "" : "\n"}/logs/\n`));
  }
  return dir;
});

const ensureClean = Effect.fn("ensureClean")(function* (dir: string) {
  const state = yield* git(["status", "--porcelain"], dir);
  if (state)
    return yield* StackError.make({
      message: `Working tree is dirty at ${dir}. Commit or discard changes first.\n${state}`,
    });
});

/** Fails unless the checkout is clean and every commit in it is already exported. */
export const assertReplaceable = Effect.fn("assertReplaceable")(function* (
  dir: string,
  mode: string,
) {
  yield* ensureClean(dir);
  const saved = yield* git(["rev-parse", "--verify", "--quiet", syncedRef(mode)], dir).pipe(
    Effect.orElseSucceed(() => ""),
  );
  const head = yield* git(["rev-parse", "HEAD"], dir);
  if (saved && saved !== head) {
    return yield* StackError.make({
      message: `Unexported commits exist at ${dir}. Use stack rebuild or save them before sync.`,
    });
  }
  // Without the sync record, only a checkout whose HEAD is already upstream is safe to replace.
  if (!saved && (yield* git(["rev-list", "-n", "1", "HEAD", "--not", "--remotes"], dir))) {
    return yield* StackError.make({
      message: `${dir} has commits that are not upstream, and its ${syncedRef(mode)} sync record is missing. Use stack rebuild or save them first. If HEAD only holds the exported stack, run git -C ${dir} update-ref ${syncedRef(mode)} HEAD, then sync again.`,
    });
  }
});

const resetToBase = Effect.fn("resetToBase")(function* (dir: string, target: Target, mode: string) {
  yield* assertReplaceable(dir, mode);
  yield* git(["fetch", "origin", target.baseBranch], dir);
  yield* git(["cat-file", "-e", `${target.baseSha}^{commit}`], dir);
  yield* git(["checkout", "--detach", "--force", target.baseSha], dir);
});

export const sync = Effect.fn("sync")(function* (
  id: string,
  mode: "full" | "pr" = "full",
  patchFile?: string,
) {
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id));
  const modeKey = mode === "pr" ? prMode(patchFile) : mode;
  if (mode === "full" && existsSync(sessionPath(id))) {
    return yield* StackError.make({
      message: `Edit session active for ${id}. Run bun run stack rebuild ${id} to save it, or bun run stack abort ${id} to discard it.`,
    });
  }
  const path = applySessionPath(id, modeKey);
  if (existsSync(path)) {
    return yield* StackError.make({
      message: `Patch apply is unfinished for ${id}. Resolve the conflict and run bun run stack continue ${id}${mode === "pr" ? " --pr" : ""}${patchFile ? ` --patch ${patchFile}` : ""}.`,
    });
  }
  const patches = seriesPaths(id, series, mode, patchFile);
  const [prSource] = patches;
  if (mode === "pr" && (prSource === undefined || patches.length !== 1)) {
    return yield* StackError.make({
      message: `No upstreamable patch ${patchFile ?? "at the front of the series"} for ${id}`,
    });
  }
  if (mode === "pr") {
    const selected = patchFile
      ? series.upstreamable.find(({ file }) => file === patchFile)
      : series.upstreamable[0];
    if (!selected) {
      return yield* StackError.make({
        message: `No upstreamable patch ${patchFile ?? "at the front of the series"} for ${id}`,
      });
    }
    yield* Effect.try({
      try: () => {
        assertPrReady(selected);
      },
      catch: (cause) => stackError(cause),
    });
  }
  const projected =
    mode === "pr" && prSource !== undefined
      ? yield* Effect.tryPromise({
          try: () => readFile(prSource, "utf8").then((patch) => projectPrPatch(patch)),
          catch: stackError,
        })
      : undefined;
  const dir = yield* cloneIfMissing(id, target, modeKey);
  yield* resetToBase(dir, target, modeKey);
  if (patches.length === 0) {
    yield* git(["update-ref", syncedRef(modeKey), "HEAD"], dir);
    return dir;
  }
  yield* Effect.promise(() => mkdir(join(root, ".stackanvil"), { recursive: true }));
  let prPatch: string | undefined;
  if (projected) {
    const file = join(root, ".stackanvil", `${id}-${modeKey}.patch`);
    yield* Effect.promise(() => writeFile(file, projected.patch));
    prPatch = file;
  }
  const session: ApplySession = { baseSha: target.baseSha, patches, nextIndex: 0, prPatch };
  yield* Effect.promise(() => writeFile(path, encodeIndentedJson(session)));
  return yield* applyRemaining(id, dir, path, mode, modeKey, session, patchFile);
});

export const continueApply = Effect.fn("continueApply")(function* (
  id: string,
  mode: "full" | "pr" = "full",
  patchFile?: string,
) {
  const modeKey = mode === "pr" ? prMode(patchFile) : mode;
  const path = applySessionPath(id, modeKey);
  if (!existsSync(path))
    return yield* StackError.make({ message: `No unfinished ${mode} patch apply for ${id}.` });
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id));
  const sessionText = yield* Effect.promise(() => readFile(path, "utf8"));
  const session: ApplySession = parseJson(ApplySessionSchema, sessionText);
  const patches = seriesPaths(id, series, mode, patchFile);
  if (session.baseSha !== target.baseSha || encodeJson(session.patches) !== encodeJson(patches)) {
    return yield* StackError.make({
      message:
        "The base or patch series changed during conflict resolution. Restore them before continuing.",
    });
  }
  const dir = workdir(id, modeKey);
  if (mode === "pr" && !session.prPatch) {
    return yield* StackError.make({
      message: "This PR apply predates test exclusion. Abort the apply, then run pr check again.",
    });
  }
  const patch = session.prPatch ?? session.patches[session.nextIndex];
  if (patch === undefined) {
    return yield* StackError.make({
      message: `No patch remains after ${session.nextIndex} applied patches. Inspect ${dir} before continuing.`,
    });
  }
  const commits = yield* commitIds(dir, target.baseSha);
  if (existsSync(join(dir, ".git", "rebase-apply"))) {
    if (commits.length !== session.nextIndex) {
      return yield* StackError.make({
        message: `Expected ${session.nextIndex} applied patches, found ${commits.length}. Inspect ${dir} before continuing.`,
      });
    }
    if (mode === "pr") yield* assertPrProductionChanges(dir, target.baseSha, true, id);
    yield* applyPatch(["am", "--continue"], dir, patch);
  } else {
    // A manual `git am --continue` already committed the stopped patch.
    const { title } = yield* Effect.tryPromise({
      try: () => readFile(patch, "utf8").then(parsePatchMessage),
      catch: stackError,
    });
    const subject =
      commits.length === session.nextIndex + 1
        ? yield* git(["log", "-1", "--format=%s"], dir)
        : undefined;
    if (subject !== title) {
      return yield* StackError.make({
        message: `Git has no active am operation in ${dir}, and HEAD is not the stopped patch ${title}. If the apply was skipped or aborted, run ${abortCommand(id, mode, patchFile)}.`,
      });
    }
    yield* ensureClean(dir);
    if (mode === "pr") yield* assertPrProductionChanges(dir, target.baseSha, false, id);
  }
  session.nextIndex++;
  yield* Effect.promise(() => writeFile(path, encodeIndentedJson(session)));
  return yield* applyRemaining(id, dir, path, mode, modeKey, session, patchFile);
});

export const assertPrProductionChanges = Effect.fn("assertPrProductionChanges")(function* (
  dir: string,
  baseSha: string,
  staged: boolean = false,
  project?: string,
) {
  const diff = yield* git(
    ["diff", "--binary", ...(staged ? ["--cached", baseSha] : [baseSha, "HEAD"])],
    dir,
  );
  const projected = yield* Effect.try({
    try: () => projectPrPatch(diff),
    catch: (cause) => stackError(cause),
  });
  if (project)
    yield* checkJavaHeaders(dir, baseSha, project, staged).pipe(Effect.mapError(stackError));
  if (projected.omittedTests)
    return yield* StackError.make({
      message:
        "PR changes include local tests or test configuration. Remove them from the PR checkout before continuing.",
    });
});

export const abortApply = Effect.fn("abortApply")(function* (
  id: string,
  mode: "full" | "pr" = "full",
  patchFile?: string,
) {
  const modeKey = mode === "pr" ? prMode(patchFile) : mode;
  const path = applySessionPath(id, modeKey);
  if (!existsSync(path)) {
    if (mode === "full" && existsSync(sessionPath(id))) return yield* abortEdit(id);
    return yield* StackError.make({
      message: `No unfinished ${mode} patch apply${mode === "full" ? " or edit" : ""} for ${id}.`,
    });
  }
  const dir = workdir(id, modeKey);
  if (existsSync(join(dir, ".git", "rebase-apply"))) yield* git(["am", "--abort"], dir);
  else {
    // A manual `git am --abort` or `git am --skip` leaves HEAD at the last applied patch.
    const sessionText = yield* Effect.promise(() => readFile(path, "utf8"));
    const session: ApplySession = parseJson(ApplySessionSchema, sessionText);
    const commits = yield* commitIds(dir, session.baseSha);
    if (commits.length !== session.nextIndex) {
      return yield* StackError.make({
        message: `Git has no active am operation in ${dir}, and HEAD is not where the apply stopped. Inspect it before removing ${path}.`,
      });
    }
  }
  yield* git(["update-ref", syncedRef(modeKey), "HEAD"], dir);
  yield* Effect.promise(() => rm(path));
  return `Aborted the patch apply in ${dir}. Run bun run ${mode === "pr" ? "pr check" : "stack sync"} ${id}${patchFile ? ` --patch ${patchFile}` : ""} to start again.`;
});

/** Discards an edit session and its uncommitted edits, and restores the stack from before the edit. */
const abortEdit = Effect.fn("abortEdit")(function* (id: string) {
  const sessionText = yield* Effect.promise(() => readFile(sessionPath(id), "utf8"));
  const session: EditSession = parseJson(EditSessionSchema, sessionText);
  const dir = workdir(id);
  // Resetting also clears a stopped cherry-pick.
  yield* git(["reset", "--hard", session.backupRef], dir);
  yield* git(["update-ref", syncedRef("full"), "HEAD"], dir);
  yield* git(["update-ref", "-d", session.backupRef], dir);
  yield* Effect.promise(() => rm(sessionPath(id)));
  return `Discarded the edit session and restored ${dir} to the stack from before the edit. No patch files changed.`;
});

function abortCommand(id: string, mode: "full" | "pr", patchFile?: string) {
  return `bun run stack abort ${id}${mode === "pr" ? " --pr" : ""}${patchFile ? ` --patch ${patchFile}` : ""}`;
}

export const commitIds = Effect.fn("commitIds")(function* (dir: string, baseSha: string) {
  const output = yield* git(["rev-list", "--reverse", `${baseSha}..HEAD`], dir);
  return output ? output.split("\n") : [];
});

export function exportCommit(dir: string, commit: string) {
  // Binary patches need their terminating blank line when there is no signature footer.
  return gitCommand(
    [
      "format-patch",
      "--binary",
      "--full-index",
      "--zero-commit",
      "--no-signature",
      "--no-stat",
      "--stdout",
      "-1",
      commit,
    ],
    dir,
    process.env,
    false,
  );
}

export const edit = Effect.fn("edit")(function* (id: string, file: string) {
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id));
  const paths = patchPaths(id, series);
  // Each group numbers its own files, so a bare filename can name patches in two groups.
  const entries = relativePatchPaths(series).map((path) => ({
    name: basename(path),
    entry: path.replaceAll("\\", "/"),
  }));
  const matches = entries.flatMap(({ name, entry }, index) =>
    file === name || file === entry ? [index] : [],
  );
  const [patchIndex] = matches;
  if (patchIndex === undefined)
    return yield* StackError.make({ message: `Patch ${file} is not in ${id}/series.json` });
  if (matches.length > 1)
    return yield* StackError.make({
      message: `Patch ${file} is ambiguous in ${id}/series.json. Name one of: ${matches.map((index) => entries[index]?.entry).join(", ")}`,
    });
  const dir = yield* sync(id);
  const commits = yield* commitIds(dir, target.baseSha);
  const commit = commits[patchIndex];
  if (commit === undefined || commits.length !== paths.length)
    return yield* StackError.make({ message: "Patch/commit count mismatch" });
  const backupRef = `refs/stackanvil/backup/${yield* Clock.currentTimeMillis}`;
  yield* git(["update-ref", backupRef, "HEAD"], dir);
  yield* Effect.promise(() => mkdir(join(root, ".stackanvil"), { recursive: true }));
  yield* Effect.promise(() =>
    writeFile(
      sessionPath(id),
      encodeIndentedJson({
        patchIndex,
        remaining: commits.slice(patchIndex + 1),
        applied: 0,
        backupRef,
      } satisfies EditSession),
    ),
  );
  yield* git(["reset", "--hard", commit], dir);
  return dir;
});

function writeSession(id: string, session: EditSession) {
  return Effect.promise(() => writeFile(sessionPath(id), encodeIndentedJson(session)));
}

/** Reports an active edit or apply session, which a stack-wide replay must not overwrite. */
export function activeSession(id: string): string | undefined {
  if (existsSync(sessionPath(id))) return `An edit session is active for ${id}.`;
  if (existsSync(applySessionPath(id, "full"))) return `A patch apply is unfinished for ${id}.`;
  return undefined;
}

/**
 * Resets the full checkout to `start` and replays `commits` on it through an edit session, then
 * exports the series. A replay conflict stops like any edit: resolve it, then run stack rebuild.
 * The backup ref keeps the previous stack reachable until the rebuild succeeds.
 */
export const replayOnto = Effect.fn("replayOnto")(function* (
  id: string,
  start: string,
  commits: readonly string[],
  patchIndex: number,
) {
  const dir = workdir(id);
  const backupRef = `refs/stackanvil/backup/${yield* Clock.currentTimeMillis}`;
  yield* git(["update-ref", backupRef, "HEAD"], dir);
  yield* Effect.promise(() => mkdir(join(root, ".stackanvil"), { recursive: true }));
  yield* writeSession(id, { patchIndex, remaining: [...commits], applied: 0, backupRef });
  yield* git(["reset", "--hard", start], dir);
  return yield* rebuild(id);
});

const requireStagedEdits = Effect.fn("requireStagedEdits")(function* (dir: string) {
  const unstaged = yield* git(["ls-files", "--modified", "--others", "--exclude-standard"], dir);
  if (unstaged)
    return yield* StackError.make({
      message: `Stage your edits before rebuilding the patch.\n${unstaged}`,
    });
});

const commitIdentities = Effect.fn("commitIdentities")(function* (
  dir: string,
  commits: readonly string[],
) {
  if (commits.length === 0) return [];
  const output = yield* git(
    ["log", "--no-walk=unsorted", "--date=raw", "--format=%an%x1f%ae%x1f%ad%x1f%s", ...commits],
    dir,
  );
  return output.split("\n");
});

/**
 * Counts pending replays that already sit at HEAD, for example after a manual
 * `git cherry-pick --continue`. Cherry-picks keep the author, author date, and subject.
 */
const replayedOutsideRebuild = Effect.fn("replayedOutsideRebuild")(function* (
  dir: string,
  baseSha: string,
  pending: readonly string[],
) {
  if (pending.length === 0) return 0;
  const commits = yield* commitIds(dir, baseSha);
  const actual = yield* commitIdentities(dir, commits.slice(-pending.length));
  const expected = yield* commitIdentities(dir, pending);
  for (let count = actual.length; count > 0; count--) {
    if (actual.slice(-count).every((identity, index) => identity === expected[index])) return count;
  }
  return 0;
});

/** A replay that stopped without conflicts or staged changes adds nothing to the edited stack. */
const replayIsEmpty = Effect.fn("replayIsEmpty")(function* (dir: string) {
  if (!existsSync(join(dir, ".git", "CHERRY_PICK_HEAD"))) return false;
  const unmerged = yield* git(["ls-files", "--unmerged"], dir);
  const staged = yield* git(["diff", "--cached", "--name-only", "HEAD"], dir);
  return !unmerged && !staged;
});

const dropEmptyReplay = Effect.fn("dropEmptyReplay")(function* (
  id: string,
  dir: string,
  session: EditSession,
) {
  const commit = required(session.remaining[session.applied], "The replayed commit");
  const subject = yield* git(["log", "-1", "--format=%s", commit], dir);
  yield* git(["cherry-pick", "--skip"], dir);
  session.dropped = [...(session.dropped ?? []), subject];
  session.applied++;
  yield* writeSession(id, session);
});

export const rebuild = Effect.fn("rebuild")(function* (id: string) {
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id, root, { allowMissing: true }));
  const dir = workdir(id);
  let session: EditSession | undefined;
  if (existsSync(sessionPath(id))) {
    const sessionText = yield* Effect.promise(() => readFile(sessionPath(id), "utf8"));
    session = parseJson(EditSessionSchema, sessionText);
    if (existsSync(join(dir, ".git", "CHERRY_PICK_HEAD"))) {
      if (yield* replayIsEmpty(dir)) yield* dropEmptyReplay(id, dir, session);
      else {
        yield* requireStagedEdits(dir);
        yield* git(["cherry-pick", "--continue"], dir);
        session.applied++;
        yield* writeSession(id, session);
      }
    } else {
      const replayed = yield* replayedOutsideRebuild(
        dir,
        target.baseSha,
        session.remaining.slice(session.applied),
      );
      if (replayed > 0) {
        session.applied += replayed;
        yield* writeSession(id, session);
      } else if (session.applied === 0) {
        yield* requireStagedEdits(dir);
        const staged = yield* git(["diff", "--cached", "--name-only"], dir);
        if (staged) yield* git(["commit", "--amend", "--no-edit"], dir);
      }
    }
    for (const commit of session.remaining.slice(session.applied)) {
      const replay = yield* git(["cherry-pick", commit], dir).pipe(
        Effect.as(undefined),
        Effect.catch((error) => Effect.succeed(error)),
      );
      if (replay && (yield* replayIsEmpty(dir))) {
        yield* dropEmptyReplay(id, dir, session);
        continue;
      }
      if (replay)
        return yield* StackError.make({
          message: `${replay.message}\nResolve the conflict in ${dir}, stage the result, then run bun run stack rebuild ${id}.`,
          cause: replay,
        });
      session.applied++;
      yield* writeSession(id, session);
    }
  }
  yield* ensureClean(dir);
  const commits = yield* commitIds(dir, target.baseSha);
  const paths = patchPaths(id, series);
  if (commits.length !== paths.length) {
    const dropped = session?.dropped?.length
      ? `\nThe edited patch already contains these later commits, so rebuild dropped them: ${session.dropped.join("; ")}. Remove their patch files and series.json entries, then run bun run stack rebuild ${id} again.`
      : "";
    return yield* StackError.make({
      message: `Expected ${paths.length} commits, found ${commits.length}. No patch files changed.${dropped}`,
    });
  }
  const exports: { path: string; patch: string }[] = [];
  const misplaced: string[] = [];
  let titleChanged = false;
  for (const [index, path] of paths.entries()) {
    const patch = yield* exportCommit(dir, required(commits[index], `The commit for ${path}`));
    if (!/^diff --git /mu.test(patch))
      return yield* StackError.make({
        message: `The commit for ${path} has no file changes. Remove the empty commit and its series.json entry. No patch files changed.`,
      });
    const message = parsePatchMessage(patch);
    const upstreamable = series.upstreamable[index - series.setup.length];
    // Commits map to series entries by position. Only the patch under edit may change its subject,
    // so any other changed subject means a commit was inserted, dropped, or reordered.
    if (index !== session?.patchIndex) {
      // A new entry without a title has no saved file yet, so only its position identifies it.
      const saved =
        upstreamable || !existsSync(path)
          ? ""
          : yield* Effect.promise(() => readFile(path, "utf8"));
      const expected = upstreamable?.title ?? (saved ? parsePatchMessage(saved).title : undefined);
      if (expected !== undefined && message.title !== expected)
        misplaced.push(`${relative(root, path)}: expected "${expected}", found "${message.title}"`);
    }
    if (upstreamable && index < series.setup.length + series.upstreamable.length) {
      if (!message.description)
        return yield* StackError.make({
          message: `${upstreamable.file} needs a commit body describing the change. No patch files changed.`,
        });
      if (upstreamable.title !== message.title) {
        upstreamable.title = message.title;
        titleChanged = true;
      }
    }
    exports.push({ path, patch });
  }
  if (misplaced.length > 0)
    return yield* StackError.make({
      message: `Commit subjects do not match their series.json entries, so the commits no longer line up with the patch files. No patch files changed.\n${misplaced.join("\n")}\nReorder the commits or update series.json to match. To reword a patch, run bun run stack edit ${id} <patch-file> and amend its commit there.`,
    });
  for (const { path, patch } of exports) {
    // A new series entry needs no placeholder file: rebuild creates it.
    const previous = existsSync(path)
      ? yield* Effect.promise(() => readFile(path, "utf8"))
      : undefined;
    if (previous !== patch) {
      yield* Effect.promise(() => mkdir(dirname(path), { recursive: true }));
      yield* Effect.promise(() => writeFile(path, patch));
    }
  }
  if (titleChanged)
    yield* Effect.promise(() =>
      writeFile(join(root, "patches", id, "series.json"), `${encodeIndentedJson(series)}\n`),
    );
  yield* git(["update-ref", syncedRef("full"), "HEAD"], dir);
  if (session) {
    yield* Effect.promise(() => rm(sessionPath(id)));
    // The exported patch files now hold the edit, and Git history holds the earlier files.
    yield* git(["update-ref", "-d", session.backupRef], dir);
  }
  return paths.length;
});

export const addPatch = Effect.fn("addPatch")(function* (
  id: string,
  group: "upstreamable" | "deferred" | "downstream",
  expectedTitle?: string,
  reason?: string,
) {
  if (group !== "upstreamable" && !reason?.trim()) {
    return yield* StackError.make({
      message: `A ${group} patch needs a reason. Pass --reason <text>.`,
    });
  }
  if (group === "deferred" && !hasPullRequestLink(reason ?? "")) {
    return yield* StackError.make({
      message: "Include the upstream PR link in --reason. Use downstream for StackAnvil policy.",
    });
  }
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id));
  const dir = workdir(id);
  yield* ensureClean(dir);
  const commits = yield* commitIds(dir, target.baseSha);
  const previous = patchPaths(id, series).length;
  if (commits.length !== previous + 1) {
    return yield* StackError.make({
      message: `Commit one new change after the current stack before adding a patch. Expected ${previous + 1} commits, found ${commits.length}.`,
    });
  }
  const added = required(commits.at(-1), "The new commit");
  const patch = yield* exportCommit(dir, added);
  const { title, description } = parsePatchMessage(patch);
  if (expectedTitle && expectedTitle !== title)
    return yield* StackError.make({
      message: `Supplied title differs from commit subject: ${title}`,
    });
  if (!description)
    return yield* StackError.make({
      message: "Add a commit body describing the patch before adding it",
    });
  const slug = title
    .toLowerCase()
    .replace(/^[a-z]+(?:\([^)]*\))?:\s*/u, "")
    .replaceAll(/[^a-z0-9]+/gu, "-")
    .replaceAll(/^-|-$/gu, "")
    .slice(0, 80)
    .replace(/-$/u, "");
  if (!slug) return yield* StackError.make({ message: "Patch title needs words for a filename" });
  // series.json holds the order, so new names carry no number. A shared counter made parallel
  // sessions pick the same number and renumber their patches when they landed.
  const file = `${slug}.patch`;
  const used = relativePatchPaths(series).map((path) => basename(path));
  const clash = patchGroups
    .map((name) => join(root, "patches", id, name, file))
    .find((path) => existsSync(path));
  if (clash || used.includes(file))
    return yield* StackError.make({
      message: `${clash ?? file} already exists. Reword the commit subject or move that patch before adding this one.`,
    });
  const path = join(root, "patches", id, group, file);
  // A project's first patch in a group also creates its group directory.
  yield* Effect.promise(() => mkdir(join(root, "patches", id, group), { recursive: true }));
  yield* Effect.promise(() => writeFile(path, patch, { flag: "wx" }));
  if (group === "upstreamable") series.upstreamable.push({ file, title });
  else (series[group] ??= []).push({ file, reason: required(reason, "The patch reason").trim() });
  yield* writeSeries(id, series);
  // Insert the new commit at the end of its group and replay later groups on top.
  const position = relativePatchPaths(series).indexOf(join(group, file));
  if (position === previous) {
    yield* rebuild(id);
    return path;
  }
  const start = position === 0 ? target.baseSha : required(commits[position - 1], "The commit");
  yield* replayOnto(id, start, [added, ...commits.slice(position, -1)], position);
  return path;
});

function writeSeries(id: string, series: Series) {
  return Effect.promise(() =>
    writeFile(join(root, "patches", id, "series.json"), `${encodeIndentedJson(series)}\n`),
  );
}
