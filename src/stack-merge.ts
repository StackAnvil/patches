import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { Effect, Record, Schema } from "effect";
import { encodeIndentedJson, encodeJson, parseJson } from "./guards.ts";
import {
  getTargets,
  getSeries,
  patchGroups,
  type PatchGroup,
  root,
  type Series,
  type Target,
  type UpstreamablePatch,
} from "./model.ts";
import { gitCommand, scratchEnvironment } from "./process.ts";
import {
  activeSession,
  assertReplaceable,
  cloneIfMissing,
  exportCommit,
  replayOnto,
  StackError,
  workdir,
} from "./stack.ts";
import {
  extractSnapshot,
  removeScratch,
  runGit,
  scratchRepository,
  seriesFiles,
} from "./stack-verify.ts";

/** One series entry. `meta` holds its series.json fields other than the file and title. */
export interface Entry {
  file: string;
  group: PatchGroup;
  meta: string;
}

const prerequisitesSchema = Schema.Struct({
  prerequisites: Schema.Struct({
    project: Schema.String,
    patch: Schema.String,
    reason: Schema.String,
    testOnly: Schema.optionalKey(Schema.Boolean),
  }).pipe(Schema.Array, Schema.mutable, Schema.optionalKey),
});
const reasonSchema = Schema.Struct({ reason: Schema.String });

/** A project's series at one revision and the commit that each of its patches produces. */
interface Side {
  target: Target;
  entries: Entry[];
  commits: Map<string, string>;
}

function entriesOf(series: Series): Entry[] {
  return [
    ...series.setup.map((file) => ({ file, group: "setup" as const, meta: "{}" })),
    ...series.upstreamable.map(({ file, title: _title, ...meta }) => ({
      file,
      group: "upstreamable" as const,
      meta: encodeJson(meta),
    })),
    ...(["deferred", "downstream"] as const).flatMap((group) =>
      (series[group] ?? []).map(({ file, ...meta }) => ({
        file,
        group,
        meta: encodeJson(meta),
      })),
    ),
  ];
}

/** Keeps our value unless only their side changed it. Two different changes conflict. */
function choose(base: string | undefined, ours: string, theirs: string, what: string): string {
  if (theirs === base || theirs === ours) return ours;
  if (ours === base) return theirs;
  throw new Error(`Both sides changed ${what}.`);
}

/** Files of `side` that kept their group and their order relative to the base. */
function keptPlacement(base: Entry[], side: Entry[]): Set<string> {
  const baseGroups = new Map(base.map(({ file, group }) => [file, group]));
  const sideFiles = new Set(side.map(({ file }) => file));
  const left = base.filter(({ file }) => sideFiles.has(file)).map(({ file }) => file);
  const right = side
    .filter(({ file, group }) => baseGroups.get(file) === group)
    .map(({ file }) => file);
  // The longest common subsequence is the largest set of entries that did not move.
  const table = Array.from({ length: left.length + 1 }, () =>
    Array.from<number>({ length: right.length + 1 }).fill(0),
  );
  const cell = (i: number, j: number) => table[i]?.[j] ?? 0;
  for (let i = left.length - 1; i >= 0; i--) {
    const row = table[i] ?? [];
    for (let j = right.length - 1; j >= 0; j--) {
      row[j] =
        left[i] === right[j] ? cell(i + 1, j + 1) + 1 : Math.max(cell(i + 1, j), cell(i, j + 1));
    }
  }
  const kept = new Set<string>();
  for (let i = 0, j = 0; i < left.length && j < right.length;) {
    const file = left[i];
    if (file !== undefined && file === right[j]) {
      kept.add(file);
      i++;
      j++;
    } else if (cell(i + 1, j) >= cell(i, j + 1)) i++;
    else j++;
  }
  return kept;
}

/**
 * Merges the order and groups of two series. Entries keep our placement unless their side
 * added, moved, or removed them. An entry their side placed follows its predecessor there.
 */
export function mergeOrder(base: Entry[], ours: Entry[], theirs: Entry[]): Entry[] {
  const baseFiles = new Set(base.map(({ file }) => file));
  const ourFiles = new Set(ours.map(({ file }) => file));
  const theirFiles = new Set(theirs.map(({ file }) => file));
  const ourKept = keptPlacement(base, ours);
  const theirKept = keptPlacement(base, theirs);
  const merged = ours.filter(({ file }) => !baseFiles.has(file) || theirFiles.has(file));
  for (const [index, entry] of theirs.entries()) {
    if (baseFiles.has(entry.file) && (theirKept.has(entry.file) || !ourFiles.has(entry.file)))
      continue;
    const current = merged.find(({ file }) => file === entry.file);
    if (current && baseFiles.has(entry.file) && !ourKept.has(entry.file))
      throw new Error(`Both sides moved ${entry.file}.`);
    if (current && current.group !== entry.group && !baseFiles.has(entry.file))
      throw new Error(`Both sides added ${entry.file} to different groups.`);
    const existing = merged.findIndex(({ file }) => file === entry.file);
    if (existing !== -1) merged.splice(existing, 1);
    const predecessor = theirs
      .slice(0, index)
      .toReversed()
      .find(({ file, group }) => group === entry.group && merged.some((e) => e.file === file));
    const after = predecessor
      ? merged.findIndex(({ file }) => file === predecessor.file)
      : merged.findLastIndex(
          ({ group }) => patchGroups.indexOf(group) < patchGroups.indexOf(entry.group),
        );
    merged.splice(after + 1, 0, current ? { ...entry, meta: current.meta } : entry);
  }
  return merged;
}

/** Applies one revision's series in the scratch repository and maps each entry to its commit. */
async function applySide(id: string, snapshot: string, directory: string): Promise<Side> {
  const target = (await getTargets(snapshot))[id];
  if (!target) throw new Error(`${id} is missing from targets.json`);
  const series = await getSeries(id, snapshot);
  try {
    await runGit(["cat-file", "-e", `${target.baseSha}^{commit}`], directory);
  } catch {
    await runGit(
      ["fetch", "-q", `https://github.com/${target.upstream}.git`, target.baseBranch],
      directory,
    );
  }
  await runGit(["checkout", "-q", "--detach", "--force", target.baseSha], directory);
  for (const patch of await seriesFiles(id, snapshot)) {
    try {
      await runGit(["am", "-q", "--3way", "--committer-date-is-author-date", patch], directory);
    } catch (error) {
      await runGit(["am", "--abort"], directory).catch(() => undefined);
      throw new Error(`${patch.slice(snapshot.length + 1)} does not apply to its base`, {
        cause: error,
      });
    }
  }
  const output = await runGit(["rev-list", "--reverse", `${target.baseSha}..HEAD`], directory);
  const shas = output ? output.split("\n") : [];
  const entries = entriesOf(series);
  if (shas.length !== entries.length)
    throw new Error(`A patch in ${id} added no commit. Run bun run stack verify patches/${id}.`);
  return {
    target,
    entries,
    commits: new Map(entries.map(({ file }, index) => [file, shas[index] ?? ""])),
  };
}

/** Three-way merges two commits over `mergeBase` without a checkout. */
async function mergeTree(directory: string, mergeBase: string, ours: string, theirs: string) {
  try {
    const output = await runGit(
      ["merge-tree", "--write-tree", "--no-messages", `--merge-base=${mergeBase}`, ours, theirs],
      directory,
    );
    return output.split("\n")[0];
  } catch {
    return undefined;
  }
}

const commitMessage = (directory: string, commit: string) =>
  runGit(["log", "-1", "--format=%B", commit], directory);

/**
 * Whether `side` keeps the message and change from `base`. An earlier patch can shift the context and
 * blob hashes of a later one without changing it, so this replays base's change on side's
 * parent and compares the trees instead of the patch text.
 */
async function sameChange(directory: string, side: string, base: string): Promise<boolean> {
  if (side === base) return true;
  const replayed = await mergeTree(directory, `${base}^`, `${side}^`, base);
  if (!replayed) return false;
  const actual = await runGit(["log", "-1", "--format=%T%x00%B", side], directory);
  return actual === `${replayed}\0${await commitMessage(directory, base)}`;
}

/** Creates a commit of `tree` on `parent` with the author and message of `source`. */
async function commitTree(directory: string, tree: string, parent: string, source: string) {
  const [name = "", email = "", date = ""] = (
    await runGit(["log", "-1", "--date=raw", "--format=%an%x00%ae%x00%ad", source], directory)
  ).split("\0");
  const message = await runGit(["log", "-1", "--format=%B", source], directory);
  return Effect.runPromise(
    gitCommand(["commit-tree", tree, "-p", parent, "-m", message], directory, {
      ...scratchEnvironment(),
      GIT_AUTHOR_NAME: name,
      GIT_AUTHOR_EMAIL: email,
      GIT_AUTHOR_DATE: date,
    }),
  );
}

/** Chooses the commit for one merged entry, combining both sides' changes when both made one. */
async function mergeCommit(
  directory: string,
  file: string,
  base: string | undefined,
  ours: string | undefined,
  theirs: string | undefined,
): Promise<string> {
  if (theirs === undefined) return ours ?? "";
  if (ours === undefined) return theirs;
  if (base === undefined) {
    if (await sameChange(directory, theirs, ours)) return ours;
    throw new Error(`Both sides added ${file} with different changes.`);
  }
  if (await sameChange(directory, theirs, base)) return ours;
  if (await sameChange(directory, ours, base)) return theirs;
  // Merge the snapshots immediately before and after the patch. Using one
  // side's parent can erase a line the other side moved out of an earlier patch.
  const parentTree = await mergeTree(directory, `${base}^`, `${ours}^`, `${theirs}^`);
  const combined = await mergeTree(directory, base, ours, theirs);
  if (!parentTree || !combined)
    throw new Error(`Both sides changed ${file}, and their edits overlap.`);
  const oursMessage = await commitMessage(directory, ours);
  const chosen = choose(
    await commitMessage(directory, base),
    oursMessage,
    await commitMessage(directory, theirs),
    `the commit message of ${file}`,
  );
  const parent = await commitTree(directory, parentTree, `${ours}^`, ours);
  return commitTree(directory, combined, parent, chosen === oursMessage ? ours : theirs);
}

interface Plan {
  target: Target;
  series: Series;
  commits: string[];
  patches: { path: string; patch: string }[];
  removed: string[];
}

/** Merges one project's series and commits from three revisions in a scratch repository. */
async function planProject(
  id: string,
  snapshots: { base: string; ours: string; theirs: string },
  directory: string,
): Promise<Plan> {
  const base = await applySide(id, snapshots.base, directory).catch(() => undefined);
  const ours = await applySide(id, snapshots.ours, directory);
  const theirs = await applySide(id, snapshots.theirs, directory);
  const baseEntries = base?.entries ?? [];
  const sha = choose(base?.target.baseSha, ours.target.baseSha, theirs.target.baseSha, "the base");
  const target = sha === ours.target.baseSha ? ours.target : theirs.target;
  for (const [deleted, kept] of [
    [theirs, ours],
    [ours, theirs],
  ] as const) {
    for (const { file } of baseEntries) {
      const commit = kept.commits.get(file);
      const original = base?.commits.get(file);
      if (deleted.commits.has(file) || commit === undefined || original === undefined) continue;
      if (!(await sameChange(directory, commit, original)))
        throw new Error(`One side removed ${file}, and the other changed it.`);
    }
  }
  const merged = mergeOrder(baseEntries, ours.entries, theirs.entries);
  const series: Series = { setup: [], upstreamable: [], deferred: [] };
  const commits: string[] = [];
  const patches: Plan["patches"] = [];
  for (const entry of merged) {
    const meta = choose(
      baseEntries.find(({ file }) => file === entry.file)?.meta,
      ours.entries.find(({ file }) => file === entry.file)?.meta ?? entry.meta,
      theirs.entries.find(({ file }) => file === entry.file)?.meta ?? entry.meta,
      `the series.json entry for ${entry.file}`,
    );
    const commit = await mergeCommit(
      directory,
      entry.file,
      base?.commits.get(entry.file),
      ours.commits.get(entry.file),
      theirs.commits.get(entry.file),
    );
    commits.push(commit);
    if (entry.group === "setup") series.setup.push(entry.file);
    else if (entry.group !== "upstreamable")
      (series[entry.group] ??= []).push({ file: entry.file, ...parseJson(reasonSchema, meta) });
    else {
      const upstreamable: UpstreamablePatch = {
        file: entry.file,
        title: await runGit(["log", "-1", "--format=%s", commit], directory),
        ...parseJson(prerequisitesSchema, meta),
      };
      series.upstreamable.push(upstreamable);
    }
    patches.push({
      path: join(root, "patches", id, entry.group, entry.file),
      // A first export keeps titles consistent until stack rebuild exports the final context.
      patch: await Effect.runPromise(exportCommit(directory, commit)),
    });
  }
  const wanted = new Set(patches.map(({ path }) => path));
  const removed = [...baseEntries, ...ours.entries, ...theirs.entries]
    .map(({ file, group }) => join(root, "patches", id, group, file))
    .filter((path, index, all) => !wanted.has(path) && all.indexOf(path) === index);
  return { target, series, commits, patches, removed };
}

/** Resolves a revision in the repository, or an empty string when it does not exist. */
async function verify(ref: string): Promise<string> {
  try {
    return await runGit(["rev-parse", "-q", "--verify", ref], root);
  } catch {
    return "";
  }
}

/** Finds the revisions of the merge, rebase, or cherry-pick that stopped in the repository. */
async function stoppedRevisions() {
  const ours = await verify("HEAD");
  for (const ref of ["REBASE_HEAD", "CHERRY_PICK_HEAD", "MERGE_HEAD"]) {
    const theirs = await verify(ref);
    if (!theirs) continue;
    const base =
      ref === "MERGE_HEAD"
        ? await runGit(["merge-base", ours, theirs], root)
        : await verify(`${theirs}^`);
    return { base, ours, theirs };
  }
  throw new Error(
    "No merge, rebase, or cherry-pick has stopped here. Start one, for example git rebase origin/main, then run bun run stack resolve when patch files conflict.",
  );
}

type Revisions = Awaited<ReturnType<typeof stoppedRevisions>>;

const targetsSchema = Schema.Record(Schema.String, Schema.Struct({ baseSha: Schema.String }));

async function pins(revision: string) {
  return parseJson(targetsSchema, await runGit(["show", `${revision}:targets.json`], root));
}

/** Projects whose patches or pinned base both sides of the stopped operation changed. */
async function changedOnBothSides(revisions: Revisions, requested: readonly string[]) {
  const [base, ours, theirs] = await Promise.all(
    [revisions.base, revisions.ours, revisions.theirs].map((revision) => pins(revision)),
  );
  const changed = async (revision: string, pinned: typeof ours, id: string) =>
    pinned?.[id]?.baseSha !== base?.[id]?.baseSha ||
    (await runGit(["diff", "--name-only", revisions.base, revision, "--", `patches/${id}`], root))
      .length > 0;
  const ids =
    requested.length > 0
      ? requested
      : [...new Set([...Record.keys(ours ?? {}), ...Record.keys(theirs ?? {})])];
  const result: string[] = [];
  for (const id of ids) {
    if ((await changed(revisions.ours, ours, id)) && (await changed(revisions.theirs, theirs, id)))
      result.push(id);
  }
  return result;
}

const stackError = (cause: unknown) =>
  StackError.make({ message: cause instanceof Error ? cause.message : String(cause), cause });

/** Merges one project in a scratch clone, then replays and exports the result in its checkout. */
const resolveProject = Effect.fn("resolveProject")(function* (
  id: string,
  revisions: Revisions,
  scratch: string,
) {
  const busy = activeSession(id);
  if (busy)
    return yield* StackError.make({
      message: `${busy} Finish it with stack rebuild or stack abort before resolving.`,
    });
  const plan = yield* Effect.tryPromise({
    try: async () => {
      const snapshots = {
        base: await extractSnapshot(revisions.base, scratch, "base"),
        ours: await extractSnapshot(revisions.ours, scratch, "ours"),
        theirs: await extractSnapshot(revisions.theirs, scratch, "theirs"),
      };
      const target =
        (await getTargets(snapshots.ours))[id] ?? (await getTargets(snapshots.theirs))[id];
      if (!target) throw new Error(`${id} is missing from targets.json.`);
      const directory = await scratchRepository(id, target, scratch);
      const result = await planProject(id, snapshots, directory);
      // The checkout fetches the merged commits from these refs before the scratch clone goes.
      for (const [index, commit] of result.commits.entries())
        await runGit(["update-ref", `refs/stackanvil/resolve/${index}`, commit], directory);
      return { ...result, directory };
    },
    catch: (cause) =>
      StackError.make({
        message: `${id}: ${cause instanceof Error ? cause.message : String(cause)} No files changed. Resolve ${id} by hand: keep one side's patches/${id}, sync it, reapply the other side's change, and rebuild.`,
        cause,
      }),
  });
  const working = yield* Effect.tryPromise({
    try: () => getTargets(root),
    catch: () => StackError.make({ message: "Resolve targets.json before the patch stacks." }),
  });
  if (working[id]?.baseSha !== plan.target.baseSha)
    return yield* StackError.make({
      message: `targets.json pins ${id} to ${working[id]?.baseSha ?? "nothing"}, but the merged stack needs ${plan.target.baseSha}. Resolve targets.json first.`,
    });
  const dir = yield* cloneIfMissing(id, plan.target, "full");
  yield* assertReplaceable(dir, "full");
  yield* gitCommand(["fetch", "-q", "origin", plan.target.baseBranch], dir);
  yield* gitCommand(
    [
      "fetch",
      "-q",
      "--prune",
      plan.directory,
      "+refs/stackanvil/resolve/*:refs/stackanvil/resolve/*",
    ],
    dir,
  );
  for (const path of plan.removed) yield* Effect.promise(() => rm(path, { force: true }));
  for (const { path, patch } of plan.patches) {
    yield* Effect.promise(() => mkdir(dirname(path), { recursive: true }));
    yield* Effect.promise(() => writeFile(path, patch));
  }
  const seriesPath = join(root, "patches", id, "series.json");
  yield* Effect.promise(() => writeFile(seriesPath, `${encodeIndentedJson(plan.series)}\n`));
  yield* replayOnto(id, plan.target.baseSha, plan.commits, -1).pipe(
    Effect.mapError((cause) =>
      StackError.make({
        message: `${cause.message}\nAfter stack rebuild succeeds, stage the stack with git add -A patches/${id}, then continue the rebase or merge.`,
        cause,
      }),
    ),
  );
  if (plan.removed.length > 0)
    yield* gitCommand(["rm", "-q", "--cached", "--ignore-unmatch", "--", ...plan.removed], root);
  yield* gitCommand(["add", "--", seriesPath, ...plan.patches.map(({ path }) => path)], root);
  return `${id}: merged ${plan.commits.length} patches and replayed them in ${workdir(id)}.`;
});

/**
 * Resolves patch stacks in a stopped merge, rebase, or cherry-pick. Patch files merge badly as
 * text, so for every project that both sides changed, this replays both stacks, merges them
 * patch by patch, replays the result in the project's checkout, exports it, and stages it.
 */
export const resolve = Effect.fn("resolve")(function* (requested: readonly string[]) {
  const revisions = yield* Effect.tryPromise({ try: stoppedRevisions, catch: stackError });
  const ids = yield* Effect.tryPromise({
    try: () => changedOnBothSides(revisions, requested),
    catch: stackError,
  });
  if (ids.length === 0) return "No patch stack changed on both sides.";
  yield* Effect.promise(() => mkdir(join(root, ".stackanvil"), { recursive: true }));
  const reports: string[] = [];
  for (const id of ids) {
    const scratch = yield* Effect.promise(() => mkdtemp(join(root, ".stackanvil", "resolve-")));
    const report = yield* resolveProject(id, revisions, scratch).pipe(
      Effect.ensuring(Effect.promise(() => removeScratch(scratch))),
    );
    reports.push(report);
  }
  return `${reports.join("\n")}\nContinue with git rebase --continue, git cherry-pick --continue, or git commit.`;
});
