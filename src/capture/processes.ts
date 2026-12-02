import { randomUUID } from "node:crypto";
import { open, rename, rm } from "node:fs/promises";
import { readProcess, type ProcessEntry } from "../replay/owned-processes.ts";

type ReadProcess = (pid: number) => ProcessEntry | undefined;

/** The kernel start time that identifies a process the capture just started. */
function processStart(pid: number, read: ReadProcess): string | undefined {
  return read(pid)?.startTicks;
}

/** Publish a private receipt without exposing a partial write to readers. */
export async function writeCaptureReceipt(path: string, value: object): Promise<void> {
  const temporary = `${path}.${randomUUID()}.tmp`;
  const file = await open(temporary, "wx", 0o600);
  try {
    try {
      await file.writeFile(`${JSON.stringify(value, null, 2)}\n`);
    } finally {
      await file.close();
    }
    await rename(temporary, path);
  } catch (error) {
    await rm(temporary, { force: true }).catch(() => undefined);
    throw error;
  }
}

/**
 * session.json outlives its processes and reboots, and the kernel then reuses their PIDs. A saved
 * PID still belongs to the capture only while its start time matches. Sessions saved before start
 * times were recorded cannot prove ownership, so their processes are never signalled.
 */
export function ownedProcessAlive(
  pid: number,
  startTicks: string | undefined,
  read: ReadProcess = readProcess,
): boolean {
  return startTicks !== undefined && processStart(pid, read) === startTicks;
}

/** Stop every video, then the proxy. A video that cannot finalize must not leave mitmdump running. */
export async function stopCaptureSession(
  videos: readonly (() => Promise<void>)[],
  proxy: () => Promise<void>,
): Promise<void> {
  const errors: unknown[] = [];
  for (const step of [...videos, proxy]) {
    try {
      await step();
    } catch (error) {
      errors.push(error);
    }
  }
  if (errors.length === 1) throw errors[0];
  if (errors.length > 1)
    throw new Error(
      errors.map((error) => (error instanceof Error ? error.message : String(error))).join(" "),
    );
}
