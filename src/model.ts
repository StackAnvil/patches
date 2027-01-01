import { existsSync } from "node:fs";
import { readFile, readdir } from "node:fs/promises";
import { join } from "node:path";
import { Record as EffectRecord, Schema } from "effect";
import { parseJson } from "./guards.ts";
import { diffPaths, projectPrPatch } from "./pr-patch.ts";
import { parsePatchMessage } from "./patch-message.ts";

export const root = join(import.meta.dir, "..");

export interface Target {
  dependsOn: string[];
  upstream: string;
  fork: string;
  prAssignees: string[];
  baseBranch: string;
  baseSha: string;
  java: string;
  publication: string;
  buildTask: string;
  artifactProject?: string;
  fabric?: { buildTask: string; artifactProject: string; prAssignees: string[] };
}

export interface UpstreamablePatch {
  file: string;
  title: string;
  prerequisites?: { project: string; patch: string; reason: string; testOnly?: boolean }[];
}

export function assertPrReady(patch: UpstreamablePatch): void {
  const required = patch.prerequisites?.filter(({ testOnly }) => !testOnly) ?? [];
  if (required.length === 0) return;
  const prerequisites = required
    .map(({ project, patch: file, reason }) => `${project}/${file}: ${reason}`)
    .join("\n");
  throw new Error(
    `${patch.file} requires upstream prerequisites before a standalone PR:\n${prerequisites}`,
  );
}

export function hasPullRequestLink(reason: string): boolean {
  return /https?:\/\/[^\s/]+\/(?:[^\s/]+\/)*pull\/[1-9]\d*\b/u.test(reason);
}

interface LocalPatch {
  file: string;
  reason: string;
}

export const patchGroups = ["setup", "upstreamable", "deferred", "downstream"] as const;
export type PatchGroup = (typeof patchGroups)[number];

export interface Series {
  setup: string[];
  upstreamable: UpstreamablePatch[];
  deferred: LocalPatch[];
  downstream?: LocalPatch[];
}

const TargetSchema = Schema.Struct({
  dependsOn: Schema.String.pipe(Schema.Array, Schema.mutable),
  upstream: Schema.String,
  fork: Schema.String,
  prAssignees: Schema.String.pipe(Schema.Array, Schema.mutable),
  baseBranch: Schema.String,
  baseSha: Schema.String,
  java: Schema.String,
  publication: Schema.String,
  buildTask: Schema.String,
  artifactProject: Schema.optionalKey(Schema.String),
  fabric: Schema.optionalKey(
    Schema.Struct({
      buildTask: Schema.String,
      artifactProject: Schema.String,
      prAssignees: Schema.String.pipe(Schema.Array, Schema.mutable),
    }),
  ),
});
const TargetsSchema = Schema.Record(Schema.String, TargetSchema);

const LocalPatches = Schema.Struct({ file: Schema.String, reason: Schema.String }).pipe(
  Schema.Array,
  Schema.mutable,
);

const SeriesSchema = Schema.Struct({
  setup: Schema.String.pipe(Schema.Array, Schema.mutable),
  upstreamable: Schema.Struct({
    file: Schema.String,
    title: Schema.String,
    prerequisites: Schema.Struct({
      project: Schema.String,
      patch: Schema.String,
      reason: Schema.String,
      testOnly: Schema.optionalKey(Schema.Boolean),
    }).pipe(Schema.Array, Schema.mutable, Schema.optionalKey),
  }).pipe(Schema.Array, Schema.mutable),
  deferred: LocalPatches,
  downstream: LocalPatches.pipe(Schema.optionalKey),
});

export async function getTargets(repository = root): Promise<Record<string, Target>> {
  const targets = parseJson(
    TargetsSchema,
    await readFile(join(repository, "targets.json"), "utf8"),
  );
  // Without a prototype, ids such as "constructor" are unknown targets instead of inherited members.
  Object.setPrototypeOf(targets, null);
  return targets;
}

export async function getTarget(id: string): Promise<Target> {
  const targets = await getTargets();
  const target = targets[id];
  if (!target)
    throw new Error(`Unknown target ${id}. Choose: ${EffectRecord.keys(targets).join(", ")}`);
  return target;
}

/** Include the Fabric reviewers and artifact only for changes shipped in the module. */
export async function fabricForPr(
  id: string,
  target: Target,
  patchFile?: string,
  repository = root,
) {
  if (!target.fabric) return undefined;
  const file = patchFile ?? (await getSeries(id, repository)).upstreamable[0]?.file;
  if (!file || !/^[a-zA-Z0-9][a-zA-Z0-9._-]*\.patch$/u.test(file))
    throw new Error(`Invalid patch filename for ${id}`);
  const source = await readFile(join(repository, "patches", id, "upstreamable", file), "utf8");
  const sections = projectPrPatch(source).patch.split(/(?=^diff --git )/mu);
  return sections.some(
    (section) =>
      section.startsWith("diff --git ") &&
      diffPaths(section).some((path) => path.startsWith("viafabricplus/")),
  )
    ? target.fabric
    : undefined;
}

export async function targetIds(): Promise<string[]> {
  return EffectRecord.keys(await getTargets());
}

/** Selecting the first upstreamable patch by name means its north-star PR, checkout, and branch. */
export async function prPatchFile(id: string, patchFile?: string): Promise<string | undefined> {
  if (patchFile === undefined) return undefined;
  const [first] = (await getSeries(id)).upstreamable;
  return first?.file === patchFile ? undefined : patchFile;
}

/**
 * Reads and validates a project's series. With `allowMissing`, an entry without a patch file is
 * accepted, so stack rebuild can export a new entry without a placeholder file.
 */
export async function getSeries(
  id: string,
  repository = root,
  { allowMissing = false } = {},
): Promise<Series> {
  const series: Series = parseJson(
    SeriesSchema,
    await readFile(join(repository, "patches", id, "series.json"), "utf8"),
  );
  const files = relativePatchPaths(series);
  if (new Set(files).size !== files.length) throw new Error(`Duplicate patch in ${id}/series.json`);
  for (const file of files) {
    if (!file.endsWith(".patch")) throw new Error(`Invalid patch name: ${file}`);
    if (allowMissing && !existsSync(join(repository, "patches", id, file))) continue;
    const patch = await readFile(join(repository, "patches", id, file), "utf8");
    const upstreamable = series.upstreamable.find(
      ({ file: name }) => file === join("upstreamable", name),
    );
    if (upstreamable) {
      const message = parsePatchMessage(patch);
      if (upstreamable.title !== message.title)
        throw new Error(`${file} subject differs from its title in ${id}/series.json`);
      if (!message.description)
        throw new Error(`${file} needs a commit body describing the change`);
    }
  }
  for (const group of ["deferred", "downstream"] as const) {
    for (const { file, reason } of series[group] ?? []) {
      if (!reason.trim()) throw new Error(`${id}/${group}/${file} needs a reason in series.json`);
    }
  }
  const targets = await getTargets(repository);
  for (const patch of series.upstreamable) {
    for (const prerequisite of patch.prerequisites ?? []) {
      if (
        !targets[prerequisite.project] ||
        !/^[a-zA-Z0-9][a-zA-Z0-9._-]*\.patch$/u.test(prerequisite.patch) ||
        !prerequisite.reason.trim() ||
        (prerequisite.testOnly !== undefined && typeof prerequisite.testOnly !== "boolean")
      ) {
        throw new Error(`Invalid prerequisite for ${id}/${patch.file}`);
      }
      await readFile(
        join(repository, "patches", prerequisite.project, "upstreamable", prerequisite.patch),
      );
    }
  }
  return series;
}

export function relativePatchPaths(series: Series): string[] {
  return patchGroups.flatMap((group) =>
    (series[group] ?? []).map((entry) =>
      join(group, typeof entry === "string" ? entry : entry.file),
    ),
  );
}

export function patchPaths(id: string, series: Series, repository = root): string[] {
  return relativePatchPaths(series).map((file) => join(repository, "patches", id, file));
}

export async function listArtifacts(dir: string): Promise<string[]> {
  const libs = join(dir, "build", "libs");
  const entries = await readdir(libs, { withFileTypes: true });
  return entries
    .filter((entry) => entry.isFile() && entry.name.endsWith(".jar"))
    .map((entry) => join(libs, entry.name))
    .filter((path) => !/-(?:dev|sources|javadoc)\.jar$|\+java8\.jar$/iu.test(path));
}
