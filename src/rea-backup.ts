import { createHash, randomUUID } from "node:crypto";
import { createReadStream } from "node:fs";
import {
  chmod,
  copyFile,
  mkdir,
  open,
  readFile,
  readdir,
  rename,
  rm,
  stat,
} from "node:fs/promises";
import { join } from "node:path";
import { Schema } from "effect";
import { errorCode } from "./guards.ts";

const dayMs = 24 * 60 * 60 * 1000;
const verifiedRecord = ".verified.json";

const ManifestSchema = Schema.Struct({
  target_sha256: Schema.String.check(Schema.isPattern(/^[a-f0-9]{64}$/iu)),
  source: Schema.Struct({
    file: Schema.String.check(Schema.isPattern(/^program-[\w-]+\.gzf$/u)),
    sha256: Schema.String.check(Schema.isPattern(/^[a-f0-9]{64}$/iu)),
  }),
});
const VerifiedSchema = Schema.Struct({ sha256: Schema.String, at: Schema.String });

export interface CheckpointBackup {
  /** The checkpoint key, which is also the directory name in ghidra-checkpoints/. */
  checkpoint: string;
  /** current: verified less than a day ago. damaged: the live .gzf does not match current.json. */
  status: "current" | "verified" | "backed-up" | "damaged";
  sha256: string;
  /** The newest backup whose .gzf matches its manifest, if one exists. */
  backup?: string;
  removed?: string[];
}

interface Manifest {
  bytes: Buffer;
  value: typeof ManifestSchema.Type;
}

async function readManifest(directory: string): Promise<Manifest | undefined> {
  const bytes = await readFile(join(directory, "current.json")).catch((readError: unknown) => {
    if (errorCode(readError) === "ENOENT") return undefined;
    throw readError;
  });
  if (bytes === undefined) return undefined;
  const value: unknown = JSON.parse(bytes.toString("utf8"));
  if (!Schema.is(ManifestSchema)(value))
    throw new Error(`${join(directory, "current.json")} is not a REA checkpoint manifest`);
  return { bytes, value };
}

/** Hash a file and, with a destination, write a full copy. A reflink would share damaged extents. */
async function hashFile(source: string, destination?: string): Promise<string> {
  const digest = createHash("sha256");
  const output = destination === undefined ? undefined : await open(destination, "wx", 0o600);
  try {
    for await (const chunk of createReadStream(source)) {
      if (!Buffer.isBuffer(chunk))
        throw new TypeError("File streams without an encoding yield Buffers.");
      digest.update(chunk);
      if (output) await output.write(chunk);
    }
    await output?.sync();
  } finally {
    await output?.close();
  }
  return digest.digest("hex");
}

/** Backup directories sort by time, because their names start with the local time of the copy. */
async function versions(directory: string): Promise<string[]> {
  return (await readdir(directory)).filter((name) => !name.startsWith(".")).toSorted();
}

const pad = (value: number) => String(value).padStart(2, "0");

function stamp(now: Date): string {
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
}

async function writeVerified(directory: string, sha256: string, now: Date): Promise<void> {
  const temporary = join(directory, `.verified-${randomUUID()}`);
  await Bun.write(temporary, `${JSON.stringify({ sha256, at: now.toISOString() })}\n`);
  await chmod(temporary, 0o600);
  await rename(temporary, join(directory, verifiedRecord));
}

async function verifiedRecently(directory: string, sha256: string, now: Date): Promise<boolean> {
  const text = await readFile(join(directory, verifiedRecord), "utf8").catch(() => undefined);
  if (text === undefined) return false;
  const record: unknown = JSON.parse(text);
  if (!Schema.is(VerifiedSchema)(record) || record.sha256 !== sha256) return false;
  const age = now.getTime() - Date.parse(record.at);
  return age >= 0 && age < dayMs;
}

/** Copy the applied-names records, which tell `rea names` what the checkpoint already holds. */
async function namesRecords(directory: string): Promise<string[]> {
  return (await readdir(directory)).filter(
    (name) => name.startsWith("applied-names-") && name.endsWith(".json"),
  );
}

async function backUp(
  checkpoints: string,
  backups: string,
  key: string,
  options: { keep: number; force: boolean; now: Date },
): Promise<CheckpointBackup | undefined> {
  const live = join(checkpoints, key);
  const manifest = await readManifest(live);
  if (!manifest) return undefined;
  const sha256 = manifest.value.source.sha256.toLowerCase();
  const directory = join(backups, key);
  await mkdir(directory, { recursive: true, mode: 0o700 });
  // A partial copy older than a day belongs to a run that stopped. A newer one can still be copying.
  for (const name of await readdir(directory)) {
    if (!name.startsWith(".partial-")) continue;
    const info = await stat(join(directory, name));
    if (options.now.getTime() - info.mtimeMs > dayMs)
      await rm(join(directory, name), { recursive: true, force: true });
  }
  const names = await versions(directory);
  const existing = names.findLast((name) => name.endsWith(`-${sha256.slice(0, 12)}`));
  const latest = names.at(-1);
  const result = (status: CheckpointBackup["status"], backup?: string): CheckpointBackup => ({
    checkpoint: key,
    status,
    sha256,
    ...(backup === undefined ? {} : { backup: join(directory, backup) }),
  });
  if (existing !== undefined) {
    if (!options.force && (await verifiedRecently(directory, sha256, options.now)))
      return result("current", existing);
    const actual = await hashFile(join(live, manifest.value.source.file));
    if (actual !== sha256) return result("damaged", existing);
    await writeVerified(directory, sha256, options.now);
    return result("verified", existing);
  }

  const partial = join(directory, `.partial-${randomUUID()}`);
  await mkdir(partial, { mode: 0o700 });
  const name = `${stamp(options.now)}-${sha256.slice(0, 12)}`;
  try {
    const actual = await hashFile(
      join(live, manifest.value.source.file),
      join(partial, manifest.value.source.file),
    );
    if (actual !== sha256) {
      await rm(partial, { recursive: true, force: true });
      return result("damaged", latest);
    }
    await Bun.write(join(partial, "current.json"), manifest.bytes);
    await chmod(join(partial, "current.json"), 0o600);
    for (const record of await namesRecords(checkpoints)) {
      await copyFile(join(checkpoints, record), join(partial, record));
      await chmod(join(partial, record), 0o600);
    }
    // Several decompiles can start together and copy the same version. Keep the first copy.
    const finished = (await versions(directory)).findLast((done) =>
      done.endsWith(`-${sha256.slice(0, 12)}`),
    );
    if (finished !== undefined) {
      await rm(partial, { recursive: true, force: true });
      return result("backed-up", finished);
    }
    await rename(partial, join(directory, name));
  } catch (copyError) {
    await rm(partial, { recursive: true, force: true });
    // Another process finished the same copy in the same second.
    if (!["ENOTEMPTY", "EEXIST"].includes(errorCode(copyError) ?? "")) throw copyError;
    return result("backed-up", name);
  }
  await writeVerified(directory, sha256, options.now);
  const all = await versions(directory);
  const removed = all.slice(0, Math.max(0, all.length - options.keep));
  for (const old of removed) await rm(join(directory, old), { recursive: true, force: true });
  return { ...result("backed-up", name), ...(removed.length > 0 ? { removed } : {}) };
}

/**
 * Back up every REA Ghidra checkpoint. A version that is already backed up is verified at most once
 * a day unless `force` is set. Each new version gets a full copy, and the newest `keep` copies stay.
 */
export async function backupReaCheckpoints(options: {
  checkpoints: string;
  backups: string;
  keep?: number;
  force?: boolean;
  now?: Date;
}): Promise<CheckpointBackup[]> {
  const keys = await readdir(options.checkpoints, { withFileTypes: true }).catch(
    (readError: unknown) => {
      if (errorCode(readError) === "ENOENT") return [];
      throw readError;
    },
  );
  await mkdir(options.backups, { recursive: true, mode: 0o700 });
  const settings = {
    keep: options.keep ?? 7,
    force: options.force ?? false,
    now: options.now ?? new Date(),
  };
  const results: CheckpointBackup[] = [];
  for (const entry of keys) {
    if (!entry.isDirectory() || entry.name.startsWith(".") || entry.name.includes(".replaced-"))
      continue;
    const backup = await backUp(options.checkpoints, options.backups, entry.name, settings);
    if (backup) results.push(backup);
  }
  return results;
}

/**
 * Restore the newest backup of the checkpoint for one target, or the named backup. The live
 * checkpoint directory moves to `<key>.replaced-<time>`, so nothing is deleted.
 */
export async function restoreReaCheckpoint(options: {
  checkpoints: string;
  backups: string;
  targetSha256: string;
  backup?: string | undefined;
  now?: Date;
}): Promise<{ checkpoint: string; restored: string; sha256: string; replaced?: string }> {
  const now = options.now ?? new Date();
  const candidates: { key: string; name: string; manifest: Manifest }[] = [];
  const keys = await readdir(options.backups).catch(() => []);
  for (const key of keys) {
    for (const name of (await versions(join(options.backups, key))).toReversed()) {
      if (options.backup !== undefined && name !== options.backup) continue;
      const manifest = await readManifest(join(options.backups, key, name));
      if (manifest?.value.target_sha256.toLowerCase() !== options.targetSha256.toLowerCase())
        continue;
      candidates.push({ key, name, manifest });
      break;
    }
  }
  if (candidates.length === 0)
    throw new Error(
      options.backup === undefined
        ? "No checkpoint backup exists for the selected target"
        : `No backup named ${options.backup} exists for the selected target`,
    );
  if (candidates.length > 1)
    throw new Error(
      `Backups for several REA profiles exist. Pass --backup with one of: ${candidates.map((c) => c.name).join(", ")}`,
    );
  const chosen = candidates[0];
  if (!chosen) throw new Error("No checkpoint backup exists for the selected target");
  const { key, name, manifest } = chosen;
  const source = join(options.backups, key, name);
  const sha256 = manifest.value.source.sha256.toLowerCase();
  const staging = join(options.checkpoints, `.restore-${randomUUID()}`);
  await mkdir(staging, { recursive: true, mode: 0o700 });
  try {
    const actual = await hashFile(
      join(source, manifest.value.source.file),
      join(staging, manifest.value.source.file),
    );
    if (actual !== sha256) throw new Error(`Backup ${source} does not match its manifest`);
    await Bun.write(join(staging, "current.json"), manifest.bytes);
    await chmod(join(staging, "current.json"), 0o600);
  } catch (copyError) {
    await rm(staging, { recursive: true, force: true });
    throw copyError;
  }
  const live = join(options.checkpoints, key);
  const replaced = `${live}.replaced-${stamp(now)}`;
  let moved = true;
  try {
    await rename(live, replaced);
  } catch (moveError) {
    if (errorCode(moveError) !== "ENOENT") throw moveError;
    moved = false;
  }
  await rename(staging, live);
  for (const record of await namesRecords(source)) {
    const temporary = join(options.checkpoints, `.${record}-${randomUUID()}`);
    await copyFile(join(source, record), temporary);
    await chmod(temporary, 0o600);
    await rename(temporary, join(options.checkpoints, record));
  }
  await writeVerified(join(options.backups, key), sha256, now);
  return { checkpoint: key, restored: source, sha256, ...(moved ? { replaced } : {}) };
}
