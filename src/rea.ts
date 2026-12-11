import { createHash, randomUUID } from "node:crypto";
import { constants, createReadStream, existsSync } from "node:fs";
import {
  chmod,
  copyFile,
  cp,
  link,
  mkdir,
  readFile,
  readdir,
  realpath,
  rename,
  rm,
  stat,
  writeFile,
} from "node:fs/promises";
import { homedir, tmpdir } from "node:os";
import { basename, dirname, isAbsolute, join, relative, resolve } from "node:path";
import { parseArgs } from "node:util";
import { Effect, Schema } from "effect";
import { runLabCommand } from "./lab/effect-runtime.ts";
import { root } from "./model.ts";
import { command, execFileAsync as execute } from "./process.ts";
import { errorCode, parseJson, stringProperty, decodeJson, optionalEnv } from "./guards.ts";
import { print, printError } from "./output.ts";
import { backupReaCheckpoints, restoreReaCheckpoint, type CheckpointBackup } from "./rea-backup.ts";
import { ghidraSlotCount, withSlot } from "./rea-lock.ts";

const reader = join(root, "native", "rea-controls", "pe.py");
/** Each checkout keeps its own selection, so agents in other worktrees cannot switch it. */
const selectionPath = join(root, ".stackanvil", "rea", "current.json");
const controlsRoot = join(root, ".stackanvil", "tools", "rea-controls-venv");
const controlsPython = join(
  controlsRoot,
  process.platform === "win32" ? "Scripts/python.exe" : "bin/python",
);
const reaVersion = "7.0.0";
const shaPattern = /^[a-f0-9]{64}$/iu;
const notesPath = join(root, "rea-notes.json");
/** Sources whose prose records earlier native findings by address. */
const mentionRoots = [join(root, "docs"), join(root, "patches")];
const jsonEvidence = ["--format", "json", "--no-retain"];
/** REA 7 summarizes large results unless asked for the complete Evidence. */
const completeEvidence = [...jsonEvidence, "--detail", "complete"];
/** A cold whole-program import of a game executable runs for hours. */
const checkpointStartupTimeoutMs = String(24 * 60 * 60 * 1000);

/**
 * Artifacts and analyses live outside every checkout, so worktrees share one verified copy of each
 * binary and can reuse earlier Evidence. The directory stays private because it holds game binaries.
 */
export function reaHome(): string {
  const configured = process.env["STACKANVIL_REA_HOME"];
  const data = process.env["XDG_DATA_HOME"];
  const home =
    configured ??
    join(data && isAbsolute(data) ? data : join(homedir(), ".local", "share"), "stackanvil", "rea");
  if (!isAbsolute(home)) throw new Error("STACKANVIL_REA_HOME must be an absolute path");
  independentName(home);
  return home;
}

const PinsSchema = Schema.Struct({
  artifacts: Schema.Array(
    Schema.Struct({
      version: Schema.String,
      name: Schema.String,
      sha256: Schema.String,
      protocol: Schema.optionalKey(Schema.Finite),
      source: Schema.String,
    }),
  ),
});
export type ReaPin = (typeof PinsSchema.Type)["artifacts"][number];

export async function readReaPins(path = join(root, "rea-artifacts.json")): Promise<ReaPin[]> {
  const { artifacts } = parseJson(PinsSchema, await readFile(path, "utf8"));
  for (const pin of artifacts)
    if (!shaPattern.test(pin.sha256)) throw new Error(`Invalid SHA-256 pin for ${pin.version}`);
  return [...artifacts];
}

function pinFor(pins: readonly ReaPin[], version: string): ReaPin {
  const pin = pins.find((candidate) => candidate.version === version);
  if (!pin)
    throw new Error(
      `No pinned REA artifact for ${version}. Pinned versions: ${pins.map((entry) => entry.version).join(", ")}`,
    );
  return pin;
}

const TargetSchema = Schema.Struct({
  schemaVersion: Schema.Literal(1),
  artifact: Schema.Struct({
    path: Schema.String,
    sha256: Schema.String,
    name: Schema.String,
    version: Schema.String,
    protocol: Schema.optionalKey(Schema.Finite),
  }),
});
type Target = typeof TargetSchema.Type;
const isTarget = Schema.is(TargetSchema);

const SliceSchema = Schema.Struct({
  sourceSha256: Schema.String,
  machine: Schema.String,
  procedureAddress: Schema.String,
  endExclusive: Schema.String,
  derivedPath: Schema.String,
  derivedSha256: Schema.String,
  scope: Schema.String,
});
type Slice = typeof SliceSchema.Type;

const isReaEvidence = Schema.is(
  Schema.Struct({
    evidence_id: Schema.String,
    subject: Schema.Struct({ identity: Schema.Struct({ sha256: Schema.String }) }),
    analysis_profile: Schema.Struct({ digest: Schema.String }),
    operation: Schema.Literal("analyze_function"),
    predicate_type: Schema.Literal("rea.analysis"),
    normalized_result: Schema.Struct({
      procedure: Schema.Struct({ address: Schema.String }),
    }),
  }),
);

const isWholeEvidence = Schema.is(
  Schema.Struct({
    evidence_id: Schema.String,
    subject: Schema.Struct({ identity: Schema.Struct({ sha256: Schema.String }) }),
    analysis_profile: Schema.Struct({ digest: Schema.String }),
    operation: Schema.Literal("analyze_function"),
    predicate_type: Schema.Literal("rea.analysis"),
    normalized_result: Schema.Struct({
      procedure: Schema.Struct({
        address: Schema.String,
        body: Schema.Struct({
          ranges: Schema.Array(Schema.Struct({ start: Schema.String, end: Schema.String })),
        }),
      }),
    }),
  }),
);

const hasPseudocode = Schema.is(
  Schema.Struct({ normalized_result: Schema.Struct({ pseudocode: Schema.NonEmptyString }) }),
);

const isReaCapture = Schema.is(
  Schema.Struct({
    evidence_id: Schema.String,
    operation: Schema.Literal("capture_process_scenario"),
    predicate_type: Schema.Literal("rea.process-capture"),
    normalized_result: Schema.Struct({
      exit: Schema.Struct({
        code: Schema.NullOr(Schema.Finite),
        signal: Schema.Finite.pipe(Schema.NullOr, Schema.optional),
      }),
      cleanup: Schema.Struct({ owned_process_group: Schema.Literal("verified") }),
    }),
  }),
);

// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
class ReaError extends Schema.TaggedError<ReaError, { readonly brand: unique symbol }>()(
  "ReaError",
  {
    message: Schema.String,
    cause: Schema.Unknown,
  },
) {}

function error(cause: unknown): ReaError {
  return Schema.is(ReaError)(cause)
    ? cause
    : ReaError.make({ message: cause instanceof Error ? cause.message : String(cause), cause });
}

function independentName(path: string): void {
  if (/pistondecompiler/iu.test(path)) throw new Error("PistonDecompiler paths are not permitted");
}

export async function independentPath(path: string): Promise<string> {
  independentName(path);
  const actual = await realpath(path);
  independentName(actual);
  return actual;
}

export async function artifactSha256(path: string): Promise<string> {
  const digest = createHash("sha256");
  for await (const chunk of createReadStream(path)) {
    if (!Buffer.isBuffer(chunk))
      throw new TypeError("File streams without an encoding yield Buffers.");
    digest.update(chunk);
  }
  return digest.digest("hex");
}

async function privateJson(path: string, value: unknown): Promise<void> {
  await writeFile(path, `${JSON.stringify(value, null, 2)}\n`, { mode: 0o600, flag: "wx" });
}

/**
 * Copy into a unique temporary file and hard-link it into place, so concurrent imports from several
 * agents never expose a partial copy. A link fails when the artifact exists, so a finished copy is
 * never replaced while another import resolves or hashes it.
 */
async function storedArtifact(home: string, sha256: string, source?: string): Promise<string> {
  independentName(home);
  await mkdir(home, { recursive: true, mode: 0o700 });
  await chmod(home, 0o700);
  await independentPath(home);
  const directory = join(home, "artifacts", sha256);
  await mkdir(directory, { recursive: true, mode: 0o700 });
  await independentPath(directory);
  const path = join(directory, "artifact");
  if (!(await Bun.file(path).exists())) {
    if (source === undefined)
      throw new Error(
        `Artifact ${sha256} is not in ${home}. Import it with bun run rea import first`,
      );
    const temporary = join(directory, `artifact-${randomUUID()}.tmp`);
    try {
      await copyFile(source, temporary, constants.COPYFILE_EXCL);
      await chmod(temporary, 0o400);
      if ((await artifactSha256(temporary)) !== sha256)
        throw new Error("Artifact SHA-256 changed while it was copied");
      await link(temporary, path).catch((linkError: unknown) => {
        // Another import finished first. Its copy passed the same checksum before it was linked.
        if (errorCode(linkError) !== "EEXIST") throw linkError;
      });
    } finally {
      await rm(temporary, { force: true });
    }
  }
  const artifact = await independentPath(path);
  if ((await artifactSha256(artifact)) !== sha256)
    throw new Error(
      "Stored artifact SHA-256 differs from the pin; the current target was not changed",
    );
  return artifact;
}

async function writeSelection(path: string, target: Target): Promise<void> {
  const directory = dirname(path);
  await mkdir(directory, { recursive: true, mode: 0o700 });
  await independentPath(directory);
  const temporary = join(directory, `current-${randomUUID()}.json`);
  await privateJson(temporary, target);
  await rename(temporary, path);
}

/**
 * Copy one finished run directory into the shared home. A unique temporary name renamed into place
 * keeps an interrupted copy from looking complete. Reflinks make the copy nearly free on btrfs.
 */
async function adoptRun(source: string, destination: string): Promise<boolean> {
  if (existsSync(destination)) return false;
  await mkdir(dirname(destination), { recursive: true, mode: 0o700 });
  const temporary = `${destination}.${randomUUID()}.tmp`;
  try {
    await cp(source, temporary, {
      recursive: true,
      errorOnExist: true,
      force: false,
      mode: constants.COPYFILE_FICLONE,
    });
    await rename(temporary, destination);
    return true;
  } catch (migrationError) {
    // Another migration adopted the same run first.
    if (existsSync(destination)) return false;
    throw migrationError;
  } finally {
    await rm(temporary, { recursive: true, force: true });
  }
}

const ControlTargetSchema = Schema.Struct({
  artifact: Schema.Struct({ sha256: Schema.String }),
});

/**
 * Move a checkout from the per-checkout layout to the shared home. Copies its artifacts, finished
 * analyses and control runs, then points its selection at the shared artifact. It never deletes
 * the old store, so the caller can compare before removing it.
 */
export async function migrateReaCheckout(checkout: string, store = reaHome()) {
  const legacy = join(resolve(checkout), ".stackanvil", "rea");
  independentName(legacy);
  const report = {
    checkout: resolve(checkout),
    artifacts: 0,
    analyses: 0,
    controls: 0,
    selection: false,
  };
  const artifacts = new Map<string, string>();
  for (const sha256 of await readdir(join(legacy, "artifacts")).catch(() => [])) {
    if (!shaPattern.test(sha256)) continue;
    const source = join(legacy, "artifacts", sha256, "artifact");
    if (!existsSync(source)) continue;
    const existed = existsSync(join(store, "artifacts", sha256.toLowerCase(), "artifact"));
    artifacts.set(sha256.toLowerCase(), await storedArtifact(store, sha256.toLowerCase(), source));
    if (!existed) report.artifacts++;
  }
  for (const name of await readdir(join(legacy, "analyses")).catch(() => [])) {
    const run = join(legacy, "analyses", name);
    const text = await readFile(join(run, "result.json"), "utf8").catch(() => undefined);
    if (text === undefined) continue;
    let value: unknown;
    try {
      value = JSON.parse(text);
    } catch {
      continue;
    }
    if (!isStoredResult(value) || !shaPattern.test(value.slice.sourceSha256)) continue;
    const sha256 = value.slice.sourceSha256.toLowerCase();
    if (await adoptRun(run, join(store, "analyses", sha256, name))) report.analyses++;
  }
  for (const name of await readdir(join(legacy, "controls")).catch(() => [])) {
    const run = join(legacy, "controls", name);
    const text = await readFile(join(run, "target.json"), "utf8").catch(() => undefined);
    if (text === undefined || !existsSync(join(run, "result.json"))) continue;
    let value: unknown;
    try {
      value = JSON.parse(text);
    } catch {
      continue;
    }
    if (!Schema.is(ControlTargetSchema)(value) || !shaPattern.test(value.artifact.sha256)) continue;
    const sha256 = value.artifact.sha256.toLowerCase();
    if (await adoptRun(run, join(store, "controls", sha256, name))) report.controls++;
  }
  const selection = join(legacy, "current.json");
  const current: unknown = JSON.parse(await readFile(selection, "utf8").catch(() => "null"));
  if (isTarget(current)) {
    const shared = artifacts.get(current.artifact.sha256.toLowerCase());
    if (shared && current.artifact.path !== shared) {
      await writeSelection(selection, {
        ...current,
        artifact: { ...current.artifact, path: shared },
      });
      report.selection = true;
    }
  }
  return report;
}

/** Select an already imported pinned artifact without its original source path. */
export async function useReaArtifact(options: {
  version: string;
  pins?: readonly ReaPin[];
  store?: string;
  selection?: string;
}): Promise<Target> {
  const pin = pinFor(options.pins ?? (await readReaPins()), options.version);
  const sha256 = pin.sha256.toLowerCase();
  const target: Target = {
    schemaVersion: 1,
    artifact: {
      path: await storedArtifact(resolve(options.store ?? reaHome()), sha256),
      sha256,
      name: pin.name,
      version: pin.version,
      ...(pin.protocol === undefined ? {} : { protocol: pin.protocol }),
    },
  };
  await writeSelection(resolve(options.selection ?? selectionPath), target);
  return target;
}

export const importReaArtifact = Effect.fn("importReaArtifact")(function* (options: {
  source: string;
  sha256: string;
  version: string;
  protocol?: number | undefined;
  /** The shared artifact home. */
  store?: string;
  /** This checkout's selection manifest. */
  selection?: string;
}) {
  return yield* Effect.tryPromise({
    try: async () => {
      if (!shaPattern.test(options.sha256)) throw new Error("Supply a 64-digit SHA-256 pin");
      if (!options.version.trim()) throw new Error("Supply an artifact version");
      if (
        options.protocol !== undefined &&
        (!Number.isSafeInteger(options.protocol) || options.protocol < 0)
      )
        throw new Error("The protocol must be a nonnegative integer");
      const source = await independentPath(resolve(options.source));
      if (!(await stat(source)).isFile()) throw new Error("The artifact must be a regular file");
      const sha256 = options.sha256.toLowerCase();
      if ((await artifactSha256(source)) !== sha256)
        throw new Error("Artifact SHA-256 differs from the pin");
      const store = await storedArtifact(resolve(options.store ?? reaHome()), sha256, source);
      const target: Target = {
        schemaVersion: 1,
        artifact: {
          path: store,
          sha256,
          name: basename(source),
          version: options.version,
          ...(options.protocol === undefined ? {} : { protocol: options.protocol }),
        },
      };
      await writeSelection(resolve(options.selection ?? selectionPath), target);
      return target;
    },
    catch: error,
  });
});

async function targetFrom(path = selectionPath): Promise<Target> {
  const manifest = await independentPath(path);
  const target: unknown = JSON.parse(await readFile(manifest, "utf8"));
  if (!isTarget(target) || !shaPattern.test(target.artifact.sha256))
    throw new Error("Invalid REA target manifest. Import a checksum-pinned artifact first");
  const artifact = await independentPath(target.artifact.path);
  if ((await artifactSha256(artifact)) !== target.artifact.sha256.toLowerCase())
    throw new Error("The current artifact no longer matches its SHA-256 pin");
  return target;
}

function environment(): NodeJS.ProcessEnv {
  const env: NodeJS.ProcessEnv = { ...process.env, PYTHONNOUSERSITE: "1" };
  delete env["PYTHONPATH"];
  delete env["PYTHONHOME"];
  delete env["VIRTUAL_ENV"];
  return env;
}

async function python(): Promise<string> {
  const selected = (await Bun.file(controlsPython).exists())
    ? controlsPython
    : Bun.which("python3");
  if (!selected) throw new Error("Install Python 3 before using REA comparison controls");
  // Keep the venv entry point: resolving its symlink for execution loses sys.prefix.
  await independentPath(selected);
  return selected;
}

export const readReaPe = Effect.fn("readReaPe")(function* (args: string[], targetPath?: string) {
  const manifest = resolve(targetPath ?? selectionPath);
  yield* Effect.tryPromise({ try: () => targetFrom(manifest), catch: error });
  const executable = yield* Effect.tryPromise({ try: python, catch: error });
  return yield* command(executable, [reader, ...args], root, {
    ...environment(),
    STACKANVIL_REA_TARGET: manifest,
  });
});

export const setupReaControls = Effect.fn("setupReaControls")(function* () {
  const system = Bun.which("python3");
  if (!system) return yield* error("Install Python 3.11 or newer first");
  yield* Effect.tryPromise({ try: () => independentPath(system), catch: error });
  yield* command(system, ["-m", "venv", controlsRoot], root, environment());
  yield* Effect.tryPromise({ try: () => independentPath(controlsPython), catch: error });
  yield* command(
    controlsPython,
    [
      "-m",
      "pip",
      "install",
      "--only-binary=:all:",
      "-r",
      join(root, "native/rea-controls/requirements.txt"),
    ],
    root,
    { ...environment(), PIP_REQUIRE_VIRTUALENV: "true" },
  );
  const receipt = yield* command(
    controlsPython,
    [
      "-c",
      [
        "import sys,json,unicorn,capstone,numpy",
        "print(json.dumps(dict(executable=sys.executable,baseExecutable=sys._base_executable,prefix=sys.prefix,python=sys.version,packages={m.__name__:dict(version=m.__version__,path=m.__file__) for m in [unicorn,capstone,numpy]})))",
      ].join(";"),
    ],
    root,
    environment(),
  );
  independentName(receipt);
  yield* Effect.tryPromise({
    try: () => writeFile(join(controlsRoot, "environment.json"), `${receipt}\n`, { mode: 0o600 }),
    catch: error,
  });
  return decodeJson(receipt);
});

export function validateReaEvidence(value: unknown, slice: Slice): { id: string; profile: string } {
  if (
    !isReaEvidence(value) ||
    value.subject.identity.sha256 !== slice.derivedSha256 ||
    value.normalized_result.procedure.address !== slice.procedureAddress
  )
    throw new Error("REA Evidence does not bind to the extracted bytes");
  return { id: value.evidence_id, profile: value.analysis_profile.digest };
}

function va(address: string): bigint {
  return BigInt(address.startsWith("0x") ? address : `0x${address}`);
}

function hex(value: bigint): string {
  return `0x${value.toString(16)}`;
}

/**
 * Whole-program Evidence must describe the pinned executable and a function body that contains the
 * requested address. Ghidra resolves an interior address to the containing function's entry.
 */
export function validateWholeEvidence(
  value: unknown,
  sha256: string,
  address: string,
): {
  id: string;
  profile: string;
  procedureAddress: string;
  endExclusive: string;
  ranges: { start: string; endExclusive: string }[];
} {
  if (!isWholeEvidence(value) || value.subject.identity.sha256 !== sha256.toLowerCase())
    throw new Error("REA Evidence does not describe the selected artifact");
  const { procedure } = value.normalized_result;
  const requested = va(address);
  const entry = va(procedure.address);
  // Ghidra body ranges are inclusive.
  const ranges = procedure.body.ranges.map((range) => [va(range.start), va(range.end)] as const);
  if (!ranges.some(([start, end]) => start <= requested && requested <= end))
    throw new Error(`REA returned ${procedure.address}, whose body does not contain ${address}`);
  // MSVC places cold chunks far from the entry. The stored span covers only the entry's own range,
  // so reuse never claims an unrelated function that sits between chunks.
  const [, entryEnd] = ranges.find(([start, end]) => start <= entry && entry <= end) ?? [
    entry,
    entry,
  ];
  return {
    id: value.evidence_id,
    profile: value.analysis_profile.digest,
    procedureAddress: hex(entry),
    endExclusive: hex(entryEnd + 1n),
    ranges: ranges.map(([start, end]) => ({ start: hex(start), endExclusive: hex(end + 1n) })),
  };
}

async function invokeRea(
  args: string[],
  run: string,
  signal: AbortSignal,
  extraEnvironment: NodeJS.ProcessEnv = {},
): Promise<unknown> {
  const cli = process.env["REA_CLI"];
  const path = process.env["PATH"];
  const executable = Bun.which(cli ?? "bunx", path === undefined ? {} : { PATH: path });
  if (!executable) throw new Error("Install Bun or set REA_CLI to a REA executable");
  await independentPath(executable);
  let result: { stdout: string; stderr: string };
  try {
    result = await execute(executable, [...(cli ? [] : [`rea-agents@${reaVersion}`]), ...args], {
      cwd: root,
      env: { ...environment(), ...extraEnvironment },
      signal,
      encoding: "utf8",
      maxBuffer: 64 * 1024 * 1024,
    });
  } catch (reaError) {
    await writeFile(join(run, "evidence.json"), stringProperty(reaError, "stdout") ?? "", {
      mode: 0o600,
    });
    await writeFile(
      join(run, "rea.stderr"),
      stringProperty(reaError, "stderr") ?? stringProperty(reaError, "message") ?? "",
      { mode: 0o600 },
    );
    throw new Error(`REA failed. Preserved its output in ${run}`, { cause: reaError });
  }
  await writeFile(join(run, "evidence.json"), result.stdout, { mode: 0o600 });
  await writeFile(join(run, "rea.stderr"), result.stderr, { mode: 0o600 });
  try {
    return JSON.parse(result.stdout) as unknown;
  } catch (parseError) {
    throw new Error(`Invalid REA JSON. Preserved its output in ${run}`, { cause: parseError });
  }
}

const manualScope = "Caller-supplied raw range";
const wholeScope = "Whole-program Ghidra checkpoint";

/** Save the pseudocode beside the result so readers need not dig through the Evidence JSON. */
async function writePseudocode(
  run: string,
  id: string,
  slice: { procedureAddress: string; endExclusive: string; sourceSha256: string; scope: string },
  text: string,
): Promise<string> {
  const path = join(run, "pseudocode.c");
  await writeFile(
    path,
    [
      `/* REA Evidence ${id}`,
      `   ${slice.procedureAddress}-${slice.endExclusive} of ${slice.sourceSha256}`,
      `   ${slice.scope} */`,
      "",
      text,
    ].join("\n"),
    { mode: 0o600, flag: "wx" },
  ).catch((writeError: unknown) => {
    // Another agent wrote the same file first.
    if (errorCode(writeError) !== "EEXIST") throw writeError;
  });
  return path;
}

const StoredResultSchema = Schema.Struct({
  id: Schema.String,
  slice: Schema.Struct({
    sourceSha256: Schema.String,
    procedureAddress: Schema.String,
    endExclusive: Schema.String,
    scope: Schema.String,
  }),
});
const isStoredResult = Schema.is(StoredResultSchema);

export interface StoredReaAnalysis {
  directory: string;
  evidenceId: string;
  procedureAddress: string;
  endExclusive: string;
  /** A caller-supplied range rather than an exception-table function span. */
  manualRange: boolean;
  /** Decompiled inside the whole-program checkpoint rather than from an extracted slice. */
  wholeProgram: boolean;
  modified: number;
}

/** Completed analyses in one artifact's directory. Failed runs have no result.json and are skipped. */
export async function storedReaAnalyses(directory: string): Promise<StoredReaAnalysis[]> {
  const runs = await readdir(directory).catch((readError: unknown) => {
    if (errorCode(readError) === "ENOENT") return [];
    throw readError;
  });
  const found: StoredReaAnalysis[] = [];
  for (const name of runs) {
    const result = join(directory, name, "result.json");
    const text = await readFile(result, "utf8").catch(() => undefined);
    if (text === undefined) continue;
    let value: unknown;
    try {
      value = JSON.parse(text);
    } catch {
      continue;
    }
    if (!isStoredResult(value)) continue;
    found.push({
      directory: join(directory, name),
      evidenceId: value.id,
      procedureAddress: value.slice.procedureAddress,
      endExclusive: value.slice.endExclusive,
      manualRange: value.slice.scope.startsWith(manualScope),
      wholeProgram: value.slice.scope === wholeScope,
      modified: (await stat(result)).mtimeMs,
    });
  }
  return found.toSorted((a, b) => b.modified - a.modified);
}

/** Runs whose analyzed range contains the address, newest first. */
export function analysesCovering(
  runs: readonly StoredReaAnalysis[],
  address: string,
): StoredReaAnalysis[] {
  const requested = va(address);
  return runs.filter(
    (run) => va(run.procedureAddress) <= requested && requested < va(run.endExclusive),
  );
}

/** Older runs kept the pseudocode only inside evidence.json. */
async function storedPseudocode(run: StoredReaAnalysis): Promise<string | null> {
  const path = join(run.directory, "pseudocode.c");
  if (await Bun.file(path).exists()) return path;
  const evidence: unknown = JSON.parse(
    await readFile(join(run.directory, "evidence.json"), "utf8").catch(() => "null"),
  );
  if (!hasPseudocode(evidence)) return null;
  const { slice } = parseJson(
    StoredResultSchema,
    await readFile(join(run.directory, "result.json"), "utf8"),
  );
  return writePseudocode(
    run.directory,
    run.evidenceId,
    slice,
    evidence.normalized_result.pseudocode,
  );
}

export async function describeReaAnalysis(run: StoredReaAnalysis) {
  return {
    directory: run.directory,
    evidenceId: run.evidenceId,
    procedureAddress: run.procedureAddress,
    endExclusive: run.endExclusive,
    manualRange: run.manualRange,
    wholeProgram: run.wholeProgram,
    result: join(run.directory, "result.json"),
    evidence: join(run.directory, "evidence.json"),
    pseudocode: await storedPseudocode(run),
  };
}

export const analyzeReaFunction = Effect.fn("analyzeReaFunction")(function* (options: {
  address: string;
  end?: string | undefined;
  target?: string | undefined;
  directory?: string;
  /** Analyze again even when an earlier run covers the same span. */
  fresh?: boolean;
}) {
  const target = yield* Effect.tryPromise({ try: () => targetFrom(options.target), catch: error });
  // Group runs by artifact so other agents can find earlier Evidence for the same binary.
  const directory = resolve(
    options.directory ?? join(reaHome(), "analyses", target.artifact.sha256.toLowerCase()),
  );
  independentName(directory);
  if (!options.fresh) {
    // The artifact is checksum-pinned, so an earlier run over the same span analyzed the same bytes.
    const earlier = yield* Effect.tryPromise({
      try: async () => {
        const covering = analysesCovering(
          await storedReaAnalyses(directory),
          options.address,
        ).filter((run) => !run.wholeProgram);
        const { end } = options;
        const match =
          end === undefined
            ? covering.find((run) => !run.manualRange)
            : covering.find(
                (run) =>
                  run.manualRange &&
                  va(run.procedureAddress) === va(options.address) &&
                  va(run.endExclusive) === va(end),
              );
        return match ? describeReaAnalysis(match) : undefined;
      },
      catch: error,
    });
    if (earlier)
      return {
        directory: earlier.directory,
        result: earlier.result,
        pseudocode: earlier.pseudocode,
        reused: true,
        names: yield* knownNamesIn(earlier.pseudocode, target.artifact.version),
      };
  }
  const run = join(directory, randomUUID());
  yield* Effect.tryPromise({
    try: async () => {
      await mkdir(directory, { recursive: true, mode: 0o700 });
      await independentPath(directory);
      await mkdir(run, { mode: 0o700 });
    },
    catch: error,
  });
  const input = join(run, "function.bin");
  const args = ["extract", "--va", options.address, "--output", input];
  if (options.end !== undefined) args.push("--end", options.end);
  const sliceText = yield* readReaPe(args, options.target);
  const slice = parseJson(SliceSchema, sliceText);
  // Bind this run to the target read before extraction, even if selection changes concurrently.
  if (slice.sourceSha256 !== target.artifact.sha256)
    return yield* error("The selected REA target changed during extraction");
  // REA receives a headerless slice, so it cannot detect the CPU itself.
  if (slice.machine !== "0x8664")
    return yield* error(
      `analyze supports AMD64 PE images only. This image's machine is ${slice.machine}`,
    );
  yield* Effect.tryPromise({
    try: () => privateJson(join(run, "source.json"), { target, slice }),
    catch: error,
  });
  const reaArgs = [
    "function",
    input,
    slice.procedureAddress,
    "--target-format",
    "raw-binary",
    "--architecture",
    "x86_64",
    "--entry-point",
    slice.procedureAddress,
    "--provider",
    "ghidra",
    ...completeEvidence,
  ];
  yield* checkGhidraInstall();
  const analysis = yield* Effect.tryPromise({
    try: async (signal) => {
      const evidence = await invokeRea(reaArgs, run, signal);
      let identity: { id: string; profile: string };
      try {
        identity = validateReaEvidence(evidence, slice);
      } catch (evidenceError) {
        throw new Error(`Invalid REA Evidence. Preserved its output in ${run}`, {
          cause: evidenceError,
        });
      }
      const pseudocode = hasPseudocode(evidence)
        ? await writePseudocode(run, identity.id, slice, evidence.normalized_result.pseudocode)
        : null;
      await privateJson(join(run, "result.json"), {
        ...identity,
        slice,
        evidence: join(run, "evidence.json"),
        pseudocode,
      });
      return { directory: run, result: join(run, "result.json"), pseudocode, reused: false };
    },
    catch: error,
  });
  return {
    ...analysis,
    names: yield* knownNamesIn(analysis.pseudocode, target.artifact.version),
  };
});

const checkGhidraInstall = Effect.fn("checkGhidraInstall")(function* () {
  const ghidra = yield* optionalEnv("GHIDRA_INSTALL_DIR");
  if (ghidra) yield* Effect.tryPromise({ try: () => independentPath(ghidra), catch: error });
});

/** One private directory holds every artifact's checkpoint; REA keys each by target and profile. */
export function checkpointDirectory(home = reaHome()): string {
  return join(home, "ghidra-checkpoints");
}

/**
 * Limit how many whole-program REA calls run at once. Each restores the checkpoint into its own
 * Ghidra process, and memory, not CPU, limits how many fit.
 */
function withGhidraSlot<T>(home: string, signal: AbortSignal, work: () => Promise<T>): Promise<T> {
  const count = ghidraSlotCount(process.env["STACKANVIL_REA_GHIDRA_SLOTS"]);
  return withSlot(
    {
      directory: join(home, "locks"),
      name: "ghidra",
      count,
      signal,
      onWait: () => {
        process.stderr.write(
          `Waiting for one of ${count} Ghidra slots. Set STACKANVIL_REA_GHIDRA_SLOTS to change the limit.\n`,
        );
      },
    },
    work,
  );
}

function checkpointBackupDirectory(home: string): string {
  return join(home, "checkpoint-backups");
}

/**
 * Back up the checkpoints before REA uses them. A version that is already backed up is verified at
 * most once a day. A damaged checkpoint stops the command, so REA does not build on it.
 */
async function guardCheckpoints(home: string, force = false): Promise<CheckpointBackup[]> {
  const results = await backupReaCheckpoints({
    checkpoints: checkpointDirectory(home),
    backups: checkpointBackupDirectory(home),
    force,
  });
  const damaged = results.find((result) => result.status === "damaged");
  if (damaged)
    throw new Error(
      `REA checkpoint ${damaged.checkpoint} does not match its current.json. ${
        damaged.backup
          ? `Stop every REA process, then run bun run rea restore to restore ${damaged.backup}.`
          : "No backup of it exists."
      }`,
    );
  return results;
}

/**
 * REA places the Ghidra project in the temporary directory. Ghidra rejects paths with dot-prefixed
 * elements such as ~/.cache, and REA then falls back to /tmp, which is often a size-limited RAM
 * disk. A whole game import needs gigabytes, so keep it in a private disk-backed directory.
 */
function checkpointTemporaryDirectory(): string {
  return process.platform === "linux"
    ? `/var/tmp/stackanvil-rea-${process.getuid?.() ?? "user"}`
    : tmpdir();
}

async function checkpointEnvironment(home: string): Promise<NodeJS.ProcessEnv> {
  const directory = checkpointDirectory(home);
  await mkdir(directory, { recursive: true, mode: 0o700 });
  await independentPath(directory);
  const temporary = process.env["STACKANVIL_REA_TMPDIR"] ?? checkpointTemporaryDirectory();
  await mkdir(temporary, { recursive: true, mode: 0o700 });
  await chmod(temporary, 0o700);
  return {
    TMPDIR: temporary,
    REA_GHIDRA_CHECKPOINT_DIR: directory,
    REA_GHIDRA_STARTUP_TIMEOUT_MS:
      process.env["REA_GHIDRA_STARTUP_TIMEOUT_MS"] ?? checkpointStartupTimeoutMs,
  };
}

/**
 * Decompile one function inside the whole executable. The first call imports and auto-analyzes the
 * complete image and saves a REA Ghidra checkpoint, which takes hours for a game build. Later calls
 * restore that checkpoint, so callees, cross references and analyst names have whole-program context.
 */
export const decompileReaWhole = Effect.fn("decompileReaWhole")(function* (options: {
  address: string;
  target?: string | undefined;
  /** The REA home that holds analyses and the checkpoint. */
  home?: string;
  fresh?: boolean;
}) {
  const target = yield* Effect.tryPromise({ try: () => targetFrom(options.target), catch: error });
  const home = resolve(options.home ?? reaHome());
  independentName(home);
  const directory = join(home, "analyses", target.artifact.sha256.toLowerCase());
  if (!options.fresh) {
    const earlier = yield* Effect.tryPromise({
      try: async () => {
        const match = analysesCovering(await storedReaAnalyses(directory), options.address).find(
          (run) => run.wholeProgram,
        );
        return match ? describeReaAnalysis(match) : undefined;
      },
      catch: error,
    });
    if (earlier)
      return {
        directory: earlier.directory,
        result: earlier.result,
        pseudocode: earlier.pseudocode,
        reused: true,
        names: yield* knownNamesIn(earlier.pseudocode, target.artifact.version),
      };
  }
  yield* checkGhidraInstall();
  yield* Effect.tryPromise({ try: () => guardCheckpoints(home), catch: error });
  const analysis = yield* Effect.tryPromise({
    try: async (signal) => {
      await mkdir(directory, { recursive: true, mode: 0o700 });
      await independentPath(directory);
      const run = join(directory, randomUUID());
      await mkdir(run, { mode: 0o700 });
      await privateJson(join(run, "source.json"), { target, scope: wholeScope });
      const checkpoint = await checkpointEnvironment(home);
      const evidence = await withGhidraSlot(home, signal, () =>
        invokeRea(
          [
            "function",
            target.artifact.path,
            hex(va(options.address)),
            "--provider",
            "ghidra",
            ...completeEvidence,
          ],
          run,
          signal,
          checkpoint,
        ),
      );
      let identity: ReturnType<typeof validateWholeEvidence>;
      try {
        identity = validateWholeEvidence(evidence, target.artifact.sha256, options.address);
      } catch (evidenceError) {
        throw new Error(`Invalid REA Evidence. Preserved its output in ${run}`, {
          cause: evidenceError,
        });
      }
      const slice = {
        sourceSha256: target.artifact.sha256.toLowerCase(),
        procedureAddress: identity.procedureAddress,
        endExclusive: identity.endExclusive,
        scope: wholeScope,
      };
      const pseudocode = hasPseudocode(evidence)
        ? await writePseudocode(run, identity.id, slice, evidence.normalized_result.pseudocode)
        : null;
      await privateJson(join(run, "result.json"), {
        id: identity.id,
        profile: identity.profile,
        slice,
        ranges: identity.ranges,
        evidence: join(run, "evidence.json"),
        pseudocode,
      });
      return { directory: run, result: join(run, "result.json"), pseudocode, reused: false };
    },
    catch: error,
  });
  return {
    ...analysis,
    names: yield* knownNamesIn(analysis.pseudocode, target.artifact.version),
  };
});

const NoteSchema = Schema.Struct({
  version: Schema.String,
  va: Schema.String,
  name: Schema.optionalKey(Schema.String),
  summary: Schema.String,
  evidence: Schema.optionalKey(Schema.String),
  sources: Schema.String.pipe(Schema.Array, Schema.optionalKey),
});
export type ReaNote = typeof NoteSchema.Type;
const NotesSchema = Schema.Struct({ notes: Schema.Array(NoteSchema) });

export async function readReaNotes(path = notesPath): Promise<ReaNote[]> {
  const text = await readFile(path, "utf8").catch((readError: unknown) => {
    if (errorCode(readError) === "ENOENT") return undefined;
    throw readError;
  });
  return text === undefined ? [] : [...parseJson(NotesSchema, text).notes];
}

/**
 * Record or update the finding for one address of one game version. Names must suit Ghidra symbols,
 * so the same name can label the function in the whole-program checkpoint.
 */
export async function writeReaNote(
  note: {
    version: string;
    va: string;
    summary?: string | undefined;
    name?: string | undefined;
    evidence?: string | undefined;
    source?: string | undefined;
  },
  path = notesPath,
): Promise<ReaNote> {
  if (!/^(0x)?[a-f0-9]+$/iu.test(note.va)) throw new Error("Supply a hexadecimal VA");
  if (note.name !== undefined && !/^[A-Za-z_][\w:]*$/u.test(note.name))
    throw new Error("Names may use letters, digits, underscores and :: only");
  const address = hex(va(note.va));
  // Agents in one checkout write notes in parallel, so serialize the read-modify-write.
  return withSlot({ directory: dirname(path), name: `.${basename(path)}`, count: 1 }, () =>
    updateNote(note, address, path),
  );
}

async function updateNote(
  note: Parameters<typeof writeReaNote>[0],
  address: string,
  path: string,
): Promise<ReaNote> {
  const notes = await readReaNotes(path);
  const index = notes.findIndex(
    (existing) => existing.version === note.version && existing.va === address,
  );
  const previous = index === -1 ? undefined : notes[index];
  const summary = note.summary ?? previous?.summary;
  if (!summary?.trim()) throw new Error("Supply --summary for a new note");
  const name = note.name ?? previous?.name;
  const evidence = note.evidence ?? previous?.evidence;
  const sources = [
    ...new Set([...(previous?.sources ?? []), ...(note.source ? [note.source] : [])]),
  ];
  const updated: ReaNote = {
    version: note.version,
    va: address,
    ...(name === undefined ? {} : { name }),
    summary: summary.trim(),
    ...(evidence === undefined ? {} : { evidence }),
    ...(sources.length === 0 ? {} : { sources }),
  };
  if (index === -1) notes.push(updated);
  else notes[index] = updated;
  notes.sort((a, b) =>
    a.version === b.version ? (va(a.va) < va(b.va) ? -1 : 1) : a.version.localeCompare(b.version),
  );
  const temporary = `${path}.${randomUUID()}.tmp`;
  await writeFile(temporary, `${JSON.stringify({ notes }, null, 2)}\n`);
  await rename(temporary, path);
  return updated;
}

const addressPattern = /(?:FUN_|LAB_|DAT_|func_0x|0x)([0-9a-f]{6,16})\b/giu;

function addressesIn(text: string): bigint[] {
  return [...text.matchAll(addressPattern)].map((match) => BigInt(`0x${match[1] ?? "0"}`));
}

/** Notes whose addresses the pseudocode mentions, such as named callees. */
export function knownNames(pseudocode: string, notes: readonly ReaNote[], version: string) {
  const mentioned = new Set(addressesIn(pseudocode).map((address) => hex(address)));
  const found: { va: string; name?: string; summary: string }[] = [];
  for (const note of notes) {
    if (note.version !== version || !mentioned.has(note.va)) continue;
    const entry: { va: string; name?: string; summary: string } = {
      va: note.va,
      summary: note.summary,
    };
    if (note.name !== undefined) entry.name = note.name;
    found.push(entry);
  }
  return found;
}

const knownNamesIn = Effect.fn("knownNamesIn")(function* (path: string | null, version: string) {
  if (path === null) return [];
  return yield* Effect.tryPromise({
    try: async () => knownNames(await readFile(path, "utf8"), await readReaNotes(), version),
    catch: error,
  });
});

export interface ReaMention {
  path: string;
  line: number;
  text: string;
}

async function filesUnder(directory: string): Promise<string[]> {
  const entries = await readdir(directory, { recursive: true, withFileTypes: true }).catch(
    (readError: unknown) => {
      if (errorCode(readError) === "ENOENT") return [];
      throw readError;
    },
  );
  return entries
    .filter((entry) => entry.isFile() && /\.(?:md|patch)$/u.test(entry.name))
    .map((entry) => join(entry.parentPath, entry.name))
    .toSorted();
}

/** A window around the first match, because audit tables keep whole paragraphs on one line. */
function excerpt(line: string, at: number): string {
  const start = Math.max(0, at - 160);
  const end = Math.min(line.length, at + 240);
  return `${start > 0 ? "…" : ""}${line.slice(start, end).trim()}${end < line.length ? "…" : ""}`;
}

/**
 * Lines in docs and patches that cite a native address and satisfy the predicate. Mentions carry no
 * game version, so confirm each against Evidence for the selected build.
 */
export async function referenceMentions(
  matches: (line: string) => number | undefined,
  roots: readonly string[] = mentionRoots,
): Promise<ReaMention[]> {
  const found: ReaMention[] = [];
  for (const directory of roots)
    for (const file of await filesUnder(directory)) {
      const lines = (await readFile(file, "utf8")).split("\n");
      for (const [index, text] of lines.entries()) {
        if (!/0x[0-9a-f]{6,}/iu.test(text)) continue;
        const at = matches(text);
        if (at !== undefined)
          found.push({ path: relative(root, file), line: index + 1, text: excerpt(text, at) });
      }
    }
  return found;
}

function inSpans(spans: readonly (readonly [bigint, bigint])[]) {
  return (line: string): number | undefined => {
    for (const match of line.matchAll(addressPattern)) {
      const address = BigInt(`0x${match[1] ?? "0"}`);
      if (spans.some(([start, end]) => start <= address && address < end)) return match.index;
    }
    return undefined;
  };
}

function containsText(term: string) {
  const lower = term.toLowerCase();
  return (line: string): number | undefined => {
    const at = line.toLowerCase().indexOf(lower);
    return at === -1 ? undefined : at;
  };
}

/** Everything already known about an address: stored runs, notes and cited findings. */
export async function findReaAddress(options: {
  address: string;
  version: string;
  analyses: string;
  notes?: string;
  roots?: readonly string[];
}) {
  const runs = analysesCovering(await storedReaAnalyses(options.analyses), options.address);
  const requested = va(options.address);
  const spans: (readonly [bigint, bigint])[] =
    runs.length === 0
      ? [[requested, requested + 1n]]
      : runs.map((run) => [va(run.procedureAddress), va(run.endExclusive)] as const);
  const notes = (await readReaNotes(options.notes)).filter(
    (note) =>
      note.version === options.version &&
      spans.some(([start, end]) => start <= va(note.va) && va(note.va) < end),
  );
  return {
    analyses: await Promise.all(runs.map((run) => describeReaAnalysis(run))),
    notes,
    mentions: await referenceMentions(inSpans(spans), options.roots),
  };
}

/** Notes, cited findings and stored pseudocode that contain the text, for any address. */
export async function findReaText(options: {
  text: string;
  version: string;
  analyses: string;
  notes?: string;
  roots?: readonly string[];
  limit?: number;
}) {
  const term = options.text.toLowerCase();
  const limit = options.limit ?? 25;
  const notes = (await readReaNotes(options.notes)).filter(
    (note) =>
      note.version === options.version &&
      `${note.name ?? ""}\n${note.summary}`.toLowerCase().includes(term),
  );
  const pseudocode: { procedureAddress: string; pseudocode: string; text: string }[] = [];
  for (const run of await storedReaAnalyses(options.analyses)) {
    if (pseudocode.length >= limit) break;
    const path = join(run.directory, "pseudocode.c");
    const lines = (await readFile(path, "utf8").catch(() => "")).split("\n");
    const line = lines.find((candidate) => candidate.toLowerCase().includes(term));
    if (line !== undefined)
      pseudocode.push({
        procedureAddress: run.procedureAddress,
        pseudocode: path,
        text: line.trim(),
      });
  }
  return {
    notes,
    mentions: (await referenceMentions(containsText(options.text), options.roots)).slice(0, limit),
    pseudocode,
  };
}

const AppliedNamesSchema = Schema.Record(Schema.String, Schema.String);

async function readAppliedNames(path: string): Promise<Record<string, string>> {
  const text = await readFile(path, "utf8").catch((readError: unknown) => {
    if (errorCode(readError) === "ENOENT") return "{}";
    throw readError;
  });
  return { ...parseJson(AppliedNamesSchema, text) };
}

async function writeAppliedNames(path: string, applied: Record<string, string>): Promise<void> {
  await writeFile(path, `${JSON.stringify(applied, null, 2)}\n`, { mode: 0o600 });
}

/**
 * Apply note names to the whole-program checkpoint so later decompilation shows them at call sites.
 * Applied names are recorded per artifact, so a later run only sends new or changed names.
 */
export const applyReaNames = Effect.fn("applyReaNames")(function* (options: {
  target?: string | undefined;
  home?: string;
  only?: string | undefined;
  notes?: string;
}) {
  const target = yield* Effect.tryPromise({ try: () => targetFrom(options.target), catch: error });
  const home = resolve(options.home ?? reaHome());
  independentName(home);
  yield* checkGhidraInstall();
  return yield* Effect.tryPromise({
    try: async (signal) => {
      const record = join(
        checkpointDirectory(home),
        `applied-names-${target.artifact.sha256.toLowerCase()}.json`,
      );
      const checkpoint = await checkpointEnvironment(home);
      await guardCheckpoints(home);
      const applied = await readAppliedNames(record);
      const named = (await readReaNotes(options.notes)).filter(
        (note): note is ReaNote & { name: string } =>
          note.version === target.artifact.version &&
          note.name !== undefined &&
          (options.only === undefined || va(note.va) === va(options.only)),
      );
      const pending = named.filter((note) => applied[note.va] !== note.name);
      const runs = join(home, "names", target.artifact.sha256.toLowerCase());
      await mkdir(runs, { recursive: true, mode: 0o700 });
      const report: { va: string; name: string; evidence: string }[] = [];
      for (const note of pending) {
        const run = join(runs, randomUUID());
        await mkdir(run, { mode: 0o700 });
        const evidence = await withGhidraSlot(home, signal, () =>
          invokeRea(
            [
              "annotate-native-function",
              target.artifact.path,
              note.va,
              "--name",
              note.name,
              "--provider",
              "ghidra",
              // annotate-native-function returns a short result and rejects --detail.
              ...jsonEvidence,
            ],
            run,
            signal,
            checkpoint,
          ),
        );
        const id = stringProperty(evidence, "evidence_id");
        if (id === undefined)
          throw new Error(
            `REA did not confirm the name for ${note.va}. Preserved its output in ${run}`,
          );
        applied[note.va] = note.name;
        await writeAppliedNames(record, applied);
        report.push({ va: note.va, name: note.name, evidence: id });
      }
      // REA saved a new checkpoint for the names, so back it up now.
      if (report.length > 0) await guardCheckpoints(home);
      return { applied: report, unchanged: named.length - pending.length };
    },
    catch: error,
  });
});

export function validateReaCapture(value: unknown): {
  id: string;
  exitCode: number | null;
  signal: number | null;
} {
  const incomplete = "REA did not return a complete process capture with verified owned cleanup";
  if (!isReaCapture(value)) throw new Error(incomplete);
  const { code } = value.normalized_result.exit;
  const signal = value.normalized_result.exit.signal ?? null;
  if (
    !(code === null || (Number.isSafeInteger(code) && code >= 0)) ||
    !(signal === null || (Number.isSafeInteger(signal) && signal >= 0))
  )
    throw new Error(incomplete);
  // REA can report code 0 together with a terminating signal. That is not a normal exit.
  return {
    id: value.evidence_id,
    exitCode: signal !== null && signal !== 0 ? null : code,
    signal,
  };
}

export const captureReaControl = Effect.fn("captureReaControl")(function* (options: {
  script: string;
  args?: string[] | undefined;
  target?: string | undefined;
  timeoutMs?: number | undefined;
}) {
  return yield* Effect.tryPromise({
    try: async (signal) => {
      const script = await independentPath(resolve(options.script));
      const path = relative(root, script);
      if (path.startsWith("..") || path.startsWith("/"))
        throw new Error("Keep comparison scripts inside this repository");
      const timeout = options.timeoutMs ?? 60_000;
      if (!Number.isSafeInteger(timeout) || timeout < 1 || timeout > 60_000)
        throw new Error("Control timeouts must be 1 to 60000 ms");
      const target = await targetFrom(options.target);
      const directory = join(reaHome(), "controls", target.artifact.sha256.toLowerCase());
      await mkdir(directory, { recursive: true, mode: 0o700 });
      await independentPath(directory);
      const run = join(directory, randomUUID());
      await mkdir(run, { mode: 0o700 });
      const snapshot = join(run, "target.json");
      await privateJson(snapshot, target);
      await privateJson(join(run, "source.json"), {
        script,
        scriptSha256: await artifactSha256(script),
        target,
        scope:
          "Selected artifact context, not proof that the script executes that artifact or establishes native parity",
      });
      const scenario = {
        executable: await python(),
        arguments: [script, ...(options.args ?? [])],
        working_directory: root,
        environment: { STACKANVIL_REA_TARGET: snapshot, PYTHONNOUSERSITE: "1" },
        timeout_ms: timeout,
        idle_timeout_ms: timeout,
        finalization_ms: 3000,
        terminal: { columns: 140, rows: 32, scrollback: 600 },
        limits: {
          output_bytes: 65_536,
          processes: 16,
          files: 40,
          file_bytes: 1_048_576,
          filesystem_depth: 1,
        },
        filesystem_observation_paths: [dirname(script)],
      };
      const scenarioPath = join(run, "scenario.json");
      await privateJson(scenarioPath, scenario);
      const evidence = await invokeRea(
        ["capture-process", scenarioPath, "--format", "json"],
        run,
        signal,
      );
      let identity: ReturnType<typeof validateReaCapture>;
      try {
        identity = validateReaCapture(evidence);
      } catch (captureError) {
        throw new Error(`Invalid REA capture. Preserved its output in ${run}`, {
          cause: captureError,
        });
      }
      await privateJson(join(run, "result.json"), {
        ...identity,
        evidence: join(run, "evidence.json"),
      });
      return { ...identity, directory: run, result: join(run, "result.json") };
    },
    catch: error,
  });
});

const help = `REA-backed binary research in StackAnvil.

  bun run rea list
  bun run rea import --artifact PATH --version VERSION [--sha256 HEX] [--protocol N]
  bun run rea use --version VERSION
  bun run rea find --va HEX
  bun run rea find --text TEXT [--limit N]
  bun run rea note --va HEX [--name NAME] [--summary TEXT] [--evidence ID] [--source PATH]
  bun run rea decompile --va HEX [--fresh]
  bun run rea names [--va HEX]
  bun run rea backup
  bun run rea restore [--backup NAME]
  bun run rea migrate [--checkout PATH]
  bun run rea inspect
  bun run rea function --va HEX
  bun run rea extract --va HEX --output PATH [--end HEX]
  bun run rea read --va HEX [--length N]
  bun run rea imports [--va HEX]
  bun run rea refs --va HEX [--limit N]
  bun run rea analyze --va HEX [--end HEX] [--fresh]
  bun run rea control --script PATH [--argument VALUE] [--timeout-ms N]
  bun run rea setup-controls

Imported artifacts and analyses are shared by every checkout in STACKANVIL_REA_HOME,
or $XDG_DATA_HOME/stackanvil/rea by default. rea-artifacts.json pins known versions;
import fills in their SHA-256 and protocol, and use selects one already imported.
Each checkout selects its target in .stackanvil/rea/current.json. Pass --target PATH for another manifest.
analyze returns an earlier run of the same span unless you pass --fresh. find --va lists earlier
runs that contain an address, notes for it, and lines in docs and patches that cite it. find --text
searches notes, cited findings and stored pseudocode. note records a finding for the selected
version in rea-notes.json; analyze and decompile list the notes for addresses their pseudocode cites.
decompile analyzes the whole executable and keeps a REA Ghidra checkpoint in the shared home.
The first decompile of a game build imports the complete image and runs for hours; later calls
restore the checkpoint. names applies note names to that checkpoint. decompile and names back up
each new checkpoint version to checkpoint-backups/ in the shared home and verify it once a day;
backup verifies and backs up now. restore replaces the checkpoint of the selected target with its
newest backup, or the named one, and keeps the replaced directory. Stop every REA process first. migrate copies an older checkout's .stackanvil/rea store into the shared
home and selects the shared artifact; it does not delete the old store.
Addresses are linked hexadecimal VAs. A manual --end makes no function-boundary claim.
Analysis runs REA with Ghidra. Set GHIDRA_INSTALL_DIR for an existing Ghidra install.
Set REA_CLI to an existing REA executable, or use the pinned rea-agents@${reaVersion} fallback.
Each analysis saves complete Evidence, source hashes, stderr and pseudocode.c in a fresh private directory.
control runs a repository Python fixture through REA process capture, with a 60 s maximum.
Reference scans report byte-pattern candidates. Check instruction alignment through REA.
RIP candidates report the end of the displacement, not a validated instruction start.
setup-controls installs pinned packages in an independent private Python environment.
It does not configure REA, install Ghidra or launch a game.
`;

export async function reaMain(args: string[]): Promise<void> {
  const [action, ...rest] = args;
  if (!action || action === "--help" || action === "help") {
    print(help);
    return;
  }
  const { values, positionals } = parseArgs({
    args: rest,
    allowPositionals: true,
    options: {
      artifact: { type: "string" },
      sha256: { type: "string" },
      version: { type: "string" },
      protocol: { type: "string" },
      va: { type: "string" },
      end: { type: "string" },
      length: { type: "string" },
      limit: { type: "string" },
      output: { type: "string" },
      target: { type: "string" },
      script: { type: "string" },
      argument: { type: "string", multiple: true },
      "timeout-ms": { type: "string" },
      fresh: { type: "boolean" },
      checkout: { type: "string" },
      text: { type: "string" },
      name: { type: "string" },
      summary: { type: "string" },
      evidence: { type: "string" },
      source: { type: "string" },
      backup: { type: "string" },
    },
  });
  if (positionals.length > 0)
    throw new Error("Unexpected positional arguments. Use bun run rea --help");
  if (values.va && !/^(0x)?[a-f0-9]+$/iu.test(values.va))
    throw new Error("Supply a hexadecimal VA");
  if (values.end && !/^(0x)?[a-f0-9]+$/iu.test(values.end))
    throw new Error("Supply a hexadecimal end address");
  if (action === "list") {
    const home = reaHome();
    const pins = await readReaPins();
    print(
      JSON.stringify(
        {
          home,
          // readReaPins returns fresh objects, so each pin can take the extra field in place.
          artifacts: pins.map((pin) =>
            Object.assign(pin, {
              imported: existsSync(join(home, "artifacts", pin.sha256.toLowerCase(), "artifact")),
            }),
          ),
        },
        null,
        2,
      ),
    );
  } else if (action === "import") {
    if (!values.artifact || !values.version)
      throw new Error("import requires --artifact and --version");
    const pin = (await readReaPins()).find((candidate) => candidate.version === values.version);
    const sha256 = values.sha256 ?? pin?.sha256;
    if (!sha256)
      throw new Error(`${values.version} is not pinned in rea-artifacts.json. Supply --sha256`);
    if (pin && pin.sha256.toLowerCase() !== sha256.toLowerCase())
      throw new Error(`--sha256 differs from the rea-artifacts.json pin for ${values.version}`);
    print(
      JSON.stringify(
        await runLabCommand(
          importReaArtifact({
            source: values.artifact,
            sha256,
            version: values.version,
            protocol: values.protocol === undefined ? pin?.protocol : Number(values.protocol),
          }),
        ),
        null,
        2,
      ),
    );
  } else if (action === "find") {
    if (Boolean(values.va) === Boolean(values.text))
      throw new Error("find requires either --va or --text");
    const { artifact } = await targetFrom(values.target);
    const analyses = join(reaHome(), "analyses", artifact.sha256.toLowerCase());
    const found = values.va
      ? await findReaAddress({ address: values.va, version: artifact.version, analyses })
      : await findReaText({
          text: values.text ?? "",
          version: artifact.version,
          analyses,
          ...(values.limit === undefined ? {} : { limit: Number(values.limit) }),
        });
    print(JSON.stringify(found, null, 2));
  } else if (action === "note") {
    if (!values.va) throw new Error("note requires --va");
    const { artifact } = await targetFrom(values.target);
    print(
      JSON.stringify(
        await writeReaNote({
          version: artifact.version,
          va: values.va,
          name: values.name,
          summary: values.summary,
          evidence: values.evidence,
          source: values.source,
        }),
        null,
        2,
      ),
    );
  } else if (action === "decompile") {
    if (!values.va) throw new Error("decompile requires --va");
    print(
      JSON.stringify(
        await runLabCommand(
          decompileReaWhole({
            address: values.va,
            target: values.target,
            fresh: values.fresh ?? false,
          }),
        ),
        null,
        2,
      ),
    );
  } else if (action === "names") {
    print(
      JSON.stringify(
        await runLabCommand(applyReaNames({ target: values.target, only: values.va })),
        null,
        2,
      ),
    );
  } else if (action === "backup") {
    const results = await guardCheckpoints(reaHome(), true);
    print(JSON.stringify(results, null, 2));
  } else if (action === "restore") {
    const home = reaHome();
    const target = await targetFrom(values.target);
    print(
      JSON.stringify(
        await restoreReaCheckpoint({
          checkpoints: checkpointDirectory(home),
          backups: checkpointBackupDirectory(home),
          targetSha256: target.artifact.sha256,
          backup: values.backup,
        }),
        null,
        2,
      ),
    );
  } else if (action === "migrate") {
    print(JSON.stringify(await migrateReaCheckout(values.checkout ?? root), null, 2));
  } else if (action === "use") {
    if (!values.version) throw new Error("use requires --version");
    print(JSON.stringify(await useReaArtifact({ version: values.version }), null, 2));
  } else if (action === "setup-controls") {
    print(JSON.stringify(await runLabCommand(setupReaControls()), null, 2));
  } else if (action === "analyze") {
    if (!values.va) throw new Error("analyze requires --va");
    print(
      JSON.stringify(
        await runLabCommand(
          analyzeReaFunction({
            address: values.va,
            end: values.end,
            target: values.target,
            fresh: values.fresh ?? false,
          }),
        ),
        null,
        2,
      ),
    );
  } else if (action === "control") {
    if (!values.script) throw new Error("control requires --script");
    const report = await runLabCommand(
      captureReaControl({
        script: values.script,
        args: values.argument,
        target: values.target,
        timeoutMs: values["timeout-ms"] === undefined ? undefined : Number(values["timeout-ms"]),
      }),
    );
    print(JSON.stringify(report, null, 2));
    if (report.exitCode !== 0) process.exitCode = 1;
  } else if (["inspect", "function", "extract", "read", "imports", "refs"].includes(action)) {
    const peArgs = [action];
    for (const name of ["va", "end", "length", "limit", "output"] as const) {
      if (values[name] !== undefined) peArgs.push(`--${name}`, values[name]);
    }
    print(await runLabCommand(readReaPe(peArgs, values.target)));
  } else throw new Error(`Unknown REA command: ${action}`);
}

if (import.meta.main) {
  try {
    await reaMain(process.argv.slice(2));
  } catch (runError: unknown) {
    printError(error(runError).message);
    process.exitCode = 1;
  }
}
