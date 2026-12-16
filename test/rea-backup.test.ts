import { afterEach, expect, test } from "bun:test";
import { createHash } from "node:crypto";
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { backupReaCheckpoints, restoreReaCheckpoint } from "../src/rea-backup.ts";
import { expectRejection } from "./helpers/expect-rejection.ts";

const directories: string[] = [];
afterEach(async () => {
  for (const directory of directories.splice(0))
    await rm(directory, { recursive: true, force: true });
});

const target = "a".repeat(64);
const key = "b".repeat(64);

async function home() {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-rea-backup-"));
  directories.push(directory);
  return {
    checkpoints: join(directory, "ghidra-checkpoints"),
    backups: join(directory, "checkpoint-backups"),
  };
}

/** Write a checkpoint the way REA does: a program .gzf and a manifest with its SHA-256. */
async function checkpoint(checkpoints: string, file: string, content: string) {
  const directory = join(checkpoints, key);
  await rm(directory, { recursive: true, force: true });
  await mkdir(directory, { recursive: true });
  await writeFile(join(directory, file), content);
  const sha256 = createHash("sha256").update(content).digest("hex");
  await writeFile(
    join(directory, "current.json"),
    JSON.stringify({
      version: 2,
      target_sha256: target,
      base_profile_digest: "c".repeat(64),
      source: { file, sha256, kind: "retained" },
    }),
  );
  await writeFile(join(checkpoints, `applied-names-${target}.json`), `{"${file}":"name"}`);
  return sha256;
}

test("backups copy each checkpoint version once and verify it at most daily", async () => {
  const h = await home();
  const sha = await checkpoint(h.checkpoints, "program-one.gzf", "first program");
  const day = new Date("2026-12-11T10:00:00");
  const [first] = await backupReaCheckpoints({ ...h, now: day });
  expect(first).toMatchObject({ checkpoint: key, status: "backed-up", sha256: sha });
  const copy = required(first?.backup);
  expect(await readFile(join(copy, "program-one.gzf"), "utf8")).toBe("first program");
  expect(JSON.parse(await readFile(join(copy, "current.json"), "utf8")).source.sha256).toBe(sha);
  expect(await readFile(join(copy, `applied-names-${target}.json`), "utf8")).toContain("name");

  const later = new Date("2026-12-11T20:00:00");
  expect((await backupReaCheckpoints({ ...h, now: later }))[0]?.status).toBe("current");
  expect((await backupReaCheckpoints({ ...h, now: later, force: true }))[0]?.status).toBe(
    "verified",
  );
  const nextDay = new Date("2026-12-13T09:00:00");
  expect((await backupReaCheckpoints({ ...h, now: nextDay }))[0]?.status).toBe("verified");
  expect(await readdir(join(h.backups, key))).toHaveLength(2); // One copy and the record.
});

test("a new checkpoint version gets its own backup and old ones beyond the limit go", async () => {
  const h = await home();
  for (const [index, hour] of ["08", "09", "10"].entries()) {
    await checkpoint(h.checkpoints, `program-${index}.gzf`, `program ${index}`);
    const [result] = await backupReaCheckpoints({
      ...h,
      keep: 2,
      now: new Date(`2026-12-11T${hour}:00:00`),
    });
    expect(result?.status).toBe("backed-up");
    if (index === 2)
      expect(result?.removed).toEqual([expect.stringMatching(/^2026-12-11T080000-/u)]);
  }
  const kept = (await readdir(join(h.backups, key))).filter((name) => !name.startsWith("."));
  expect(kept.sort().map((name) => name.slice(0, 17))).toEqual([
    "2026-12-11T090000",
    "2026-12-11T100000",
  ]);
});

test("a damaged checkpoint is reported, never backed up, and restore brings back the copy", async () => {
  const h = await home();
  const sha = await checkpoint(h.checkpoints, "program-one.gzf", "first program");
  await backupReaCheckpoints({ ...h, now: new Date("2026-12-11T10:00:00") });
  await writeFile(join(h.checkpoints, key, "program-one.gzf"), "first progrXm");
  await writeFile(join(h.checkpoints, `applied-names-${target}.json`), "{}");

  const [damaged] = await backupReaCheckpoints({ ...h, force: true });
  expect(damaged).toMatchObject({ status: "damaged", sha256: sha });
  expect(await readdir(join(h.backups, key))).toHaveLength(2);

  const now = new Date("2026-12-12T08:00:00");
  const restored = await restoreReaCheckpoint({ ...h, targetSha256: target, now });
  expect(restored).toMatchObject({ checkpoint: key, sha256: sha, restored: damaged?.backup });
  expect(await readFile(join(h.checkpoints, key, "program-one.gzf"), "utf8")).toBe("first program");
  expect(await readFile(join(h.checkpoints, `applied-names-${target}.json`), "utf8")).toContain(
    "name",
  );
  // The damaged directory is kept beside the restored one, and backups skip it.
  expect(
    await readFile(
      join(h.checkpoints, `${key}.replaced-2026-12-12T080000`, "program-one.gzf"),
      "utf8",
    ),
  ).toBe("first progrXm");
  expect((await backupReaCheckpoints({ ...h, force: true })).map((r) => r.status)).toEqual([
    "verified",
  ]);
  await expectRejection(
    restoreReaCheckpoint({ ...h, targetSha256: "d".repeat(64) }),
    "No checkpoint backup",
  );
});

function required<T>(value: T | undefined): T {
  if (value === undefined) throw new Error("Expected a value");
  return value;
}
