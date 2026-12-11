import { mkdir, open, readFile, rm, stat } from "node:fs/promises";
import { totalmem } from "node:os";
import { join } from "node:path";
import { errorCode } from "./guards.ts";

/** Short holds such as a note write free their slot within milliseconds, so start polling fast. */
const firstPollMs = 20;
const lastPollMs = 500;
/** A slot file that is still empty after this long belongs to a process that stopped while writing. */
const emptySlotMs = 10_000;

/**
 * Each whole-program REA call restores the checkpoint into its own Ghidra process, which peaks at
 * about 5 GB for a game build. Allow one call per 8 GiB of memory unless the caller sets a count.
 */
export function ghidraSlotCount(configured: string | undefined): number {
  if (configured !== undefined) {
    const count = Number(configured);
    if (!Number.isSafeInteger(count) || count < 1)
      throw new Error("STACKANVIL_REA_GHIDRA_SLOTS must be a positive integer");
    return count;
  }
  return Math.max(1, Math.floor(totalmem() / 2 ** 33));
}

function alive(pid: number): boolean {
  try {
    process.kill(pid, 0);
    return true;
  } catch (killError) {
    // EPERM means that the process exists but belongs to another user.
    return errorCode(killError) === "EPERM";
  }
}

/** Remove a slot file whose process ended. Return true when the slot is free. */
async function reclaim(path: string): Promise<boolean> {
  const text = await readFile(path, "utf8").catch((readError: unknown) => {
    if (errorCode(readError) === "ENOENT") return undefined;
    throw readError;
  });
  if (text === undefined) return true;
  const pid = Number(text.trim());
  if (Number.isSafeInteger(pid) && pid > 0) {
    if (alive(pid)) return false;
  } else {
    const info = await stat(path).catch(() => undefined);
    if (info && Date.now() - info.mtimeMs < emptySlotMs) return false;
  }
  await rm(path, { force: true });
  return true;
}

async function tryTake(path: string): Promise<boolean> {
  try {
    const handle = await open(path, "wx", 0o600);
    try {
      await handle.write(`${process.pid}\n`);
    } finally {
      await handle.close();
    }
    return true;
  } catch (openError) {
    if (errorCode(openError) === "EEXIST") return false;
    throw openError;
  }
}

/**
 * Run `work` while this process holds one of `count` slots named `name` in `directory`. Slots are
 * files that hold the owner's process ID, so every process on the host shares them, and a slot of a
 * process that ended is taken over. The call waits until a slot is free.
 */
export async function withSlot<T>(
  options: {
    directory: string;
    name: string;
    count: number;
    signal?: AbortSignal | undefined;
    onWait?: (() => void) | undefined;
  },
  work: () => Promise<T>,
): Promise<T> {
  await mkdir(options.directory, { recursive: true, mode: 0o700 });
  let waited = false;
  let poll = firstPollMs;
  for (;;) {
    options.signal?.throwIfAborted();
    for (let index = 1; index <= options.count; index += 1) {
      const path = join(options.directory, `${options.name}-${index}.lock`);
      if (!(await tryTake(path)) && !((await reclaim(path)) && (await tryTake(path)))) continue;
      try {
        return await work();
      } finally {
        await rm(path, { force: true });
      }
    }
    if (!waited) options.onWait?.();
    waited = true;
    await Bun.sleep(poll);
    poll = Math.min(poll * 2, lastPollMs);
  }
}
