import { afterEach, expect, test } from "bun:test";
import { createHash } from "node:crypto";
import { mkdir, mkdtemp, readdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { readReaNotes, writeReaNote } from "../src/rea.ts";
import { backupReaCheckpoints } from "../src/rea-backup.ts";
import { ghidraSlotCount, withSlot } from "../src/rea-lock.ts";

const directories: string[] = [];
afterEach(async () => {
  for (const directory of directories.splice(0))
    await rm(directory, { recursive: true, force: true });
});

async function workspace() {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-rea-lock-"));
  directories.push(directory);
  return directory;
}

test("slots let at most the given number of callers run at once", async () => {
  const directory = await workspace();
  let running = 0;
  let peak = 0;
  let waits = 0;
  await Promise.all(
    Array.from({ length: 6 }, () =>
      withSlot({ directory, name: "ghidra", count: 2, onWait: () => (waits += 1) }, async () => {
        running += 1;
        peak = Math.max(peak, running);
        await Bun.sleep(50);
        running -= 1;
      }),
    ),
  );
  expect(peak).toBe(2);
  expect(waits).toBeGreaterThan(0);
  expect(await readdir(directory)).toEqual([]);
});

test("a slot held by a process that ended is taken over", async () => {
  const directory = await workspace();
  const ended = Bun.spawn(["true"]);
  await ended.exited;
  await writeFile(join(directory, "ghidra-1.lock"), `${ended.pid}\n`);
  expect(await withSlot({ directory, name: "ghidra", count: 1 }, async () => "ran")).toBe("ran");
});

test("the slot count follows the setting and otherwise the memory size", () => {
  expect(ghidraSlotCount("3")).toBe(3);
  expect(() => ghidraSlotCount("0")).toThrow("positive integer");
  expect(ghidraSlotCount(undefined)).toBeGreaterThanOrEqual(1);
});

test("parallel note writes keep every note", async () => {
  const path = join(await workspace(), "rea-notes.json");
  await Promise.all(
    Array.from({ length: 12 }, (_, index) =>
      writeReaNote(
        { version: "1.2.3", va: (0x140001000 + index * 0x10).toString(16), summary: `F${index}` },
        path,
      ),
    ),
  );
  expect(await readReaNotes(path)).toHaveLength(12);
});

test("parallel backups of one new checkpoint version keep one copy", async () => {
  const home = await workspace();
  const checkpoints = join(home, "ghidra-checkpoints");
  const key = "b".repeat(64);
  await mkdir(join(checkpoints, key), { recursive: true });
  const content = "program bytes";
  await writeFile(join(checkpoints, key, "program-one.gzf"), content);
  await writeFile(
    join(checkpoints, key, "current.json"),
    JSON.stringify({
      target_sha256: "a".repeat(64),
      source: {
        file: "program-one.gzf",
        sha256: createHash("sha256").update(content).digest("hex"),
      },
    }),
  );
  const backups = join(home, "checkpoint-backups");
  const results = await Promise.all(
    Array.from({ length: 4 }, () => backupReaCheckpoints({ checkpoints, backups })),
  );
  expect(results.flat().every((result) => result.status !== "damaged")).toBe(true);
  const kept = (await readdir(join(backups, key))).filter((name) => !name.startsWith("."));
  expect(kept).toHaveLength(1);
});
