import { relative } from "node:path";
import { Effect } from "effect";
import { getSeries, getTarget, patchPaths, root } from "./model.ts";
import { diffPaths, projectPrPatch } from "./pr-patch.ts";
import { git, gitCommand } from "./process.ts";
import { commitIds, StackError, sync, workdir } from "./stack.ts";

/** Old-side line ranges of each changed file in a unified diff, keyed by the old path. */
function oldRanges(diff: string): Map<string, [number, number][]> {
  const ranges = new Map<string, [number, number][]>();
  let path: string | undefined;
  for (const line of diff.split("\n")) {
    // Git appends a tab to the --- header for paths with spaces. Use the file header instead.
    if (line.startsWith("diff --git ")) [path] = diffPaths(line);
    else if (path !== undefined && line.startsWith("@@ ")) {
      const match = /^@@ -(\d+)(?:,(\d+))? /u.exec(line);
      const start = Number(match?.[1] ?? 0);
      const count = Number(match?.[2] ?? 1);
      if (count > 0) ranges.set(path, [...(ranges.get(path) ?? []), [start, start + count - 1]]);
    }
  }
  return ranges;
}

/**
 * Lists the earlier patches whose lines an upstreamable patch changes or uses as context. Those
 * patches must reach upstream first, or the PR checkout cannot apply the patch to the pinned base.
 * Only text is checked: `pr build` still finds a dependency on an API that another patch adds.
 */
export const prDependencies = Effect.fn("prDependencies")(function* (
  id: string,
  patchFile?: string,
) {
  const target = yield* Effect.promise(() => getTarget(id));
  const series = yield* Effect.promise(() => getSeries(id));
  const index = patchFile ? series.upstreamable.findIndex(({ file }) => file === patchFile) : 0;
  const entry = series.upstreamable[index];
  if (!entry)
    return yield* StackError.make({
      message: `No upstreamable patch ${patchFile ?? "at the front of the series"} for ${id}`,
    });
  const paths = patchPaths(id, series);
  const position = series.setup.length + index;
  const dir = workdir(id);
  const current = yield* commitIds(dir, target.baseSha).pipe(Effect.orElseSucceed(() => []));
  const subject = current[position]
    ? yield* git(["log", "-1", "--format=%s", current[position]], dir)
    : undefined;
  // Reuse the checkout when it holds this series. Otherwise sync it, which keeps unexported work.
  if (current.length !== paths.length || subject !== entry.title) yield* sync(id);
  const commits = yield* commitIds(dir, target.baseSha);
  const commit = commits[position];
  if (commit === undefined)
    return yield* StackError.make({ message: "Patch/commit count mismatch" });
  const diff = yield* gitCommand(
    [
      "-c",
      "core.quotePath=false",
      "diff",
      "--no-color",
      "--no-renames",
      "--default-prefix",
      "-U3",
      `${commit}^`,
      commit,
    ],
    dir,
    process.env,
    false,
  );
  // Blame only the hunks that the upstream PR will actually use.
  const gradleRanges = new Map<string, [number, number][]>();
  const projected = yield* Effect.try({
    try: () => projectPrPatch(diff, id, gradleRanges),
    catch: (cause) => StackError.make({ message: String(cause), cause }),
  });
  const owners = new Map<string, Set<string>>();
  for (const [path, projectedRanges] of oldRanges(projected.patch)) {
    const ranges = gradleRanges.get(path) ?? projectedRanges;
    const blame = yield* git(
      [
        "blame",
        "--porcelain",
        ...ranges.flatMap(([start, end]) => ["-L", `${start},${end}`]),
        `${commit}^`,
        "--",
        path,
      ],
      dir,
    );
    for (const line of blame.split("\n")) {
      const sha = /^([0-9a-f]{40}) /u.exec(line)?.[1];
      const owner = sha === undefined ? -1 : commits.indexOf(sha);
      if (owner < 0) continue;
      const file = relative(root, paths[owner] ?? "");
      owners.set(file, (owners.get(file) ?? new Set()).add(path));
    }
  }
  const declared = new Set(
    (entry.prerequisites ?? [])
      .filter(({ project }) => project === id)
      .map(({ patch }) => `patches/${id}/upstreamable/${patch}`),
  );
  const lines = [`${entry.file} uses lines from ${owners.size} earlier patches:`];
  for (const [file, files] of owners) {
    const note = file.includes("/setup/")
      ? "setup, which a PR never includes: move the change off these lines"
      : declared.has(file)
        ? "declared"
        : "missing from prerequisites";
    lines.push(`- ${file} (${note}): ${[...files].join(", ")}`);
  }
  for (const file of declared) {
    if (!owners.has(file))
      lines.push(`- ${file} is declared but shares no lines. Keep it only for an API dependency.`);
  }
  return lines.join("\n");
});
