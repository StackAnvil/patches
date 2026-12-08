import type { ChildProcess } from "node:child_process";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { open, type FileHandle } from "node:fs/promises";
import { errorCode } from "../guards.ts";
import { Effect } from "effect";

export interface ProcessIdentity {
  pid: number;
  startTicks: string;
}
export interface ProcessEntry extends ProcessIdentity {
  parent: number;
}
interface ProcessSystem {
  read: (pid: number) => ProcessEntry | undefined;
  ids: () => number[];
  signal: (pid: number, signal: NodeJS.Signals) => void;
}

/** Reads a live process's parent and kernel start time; exited and zombie processes are undefined. */
export function readProcess(pid: number): ProcessEntry | undefined {
  try {
    const value = readFileSync(`/proc/${pid}/stat`, "utf8");
    const fields = value.slice(value.lastIndexOf(")") + 2).split(" ");
    if (fields[0] === "Z") return undefined;
    const startTicks = fields[19];
    if (startTicks === undefined) throw new Error(`Process ${pid} has malformed status.`);
    return { pid, parent: Number(fields[1]), startTicks };
  } catch (error) {
    if (errorCode(error) === "ENOENT" || errorCode(error) === "ESRCH") return undefined;
    throw error;
  }
}

/**
 * Live capture saves PIDs and later signals them, so it needs /proc start times to prove that a
 * saved PID was not reused. Reject platforms without that evidence before spawning anything.
 */
export function requireProcessIdentitySupport(
  platform: NodeJS.Platform = process.platform,
  procAvailable: boolean = existsSync("/proc/self/stat"),
): void {
  if (platform !== "linux" || !procAvailable)
    throw new Error(
      "Live capture process tracking requires Linux /proc. This platform is unsupported.",
    );
}

const procfsSystem: ProcessSystem = {
  read: readProcess,
  ids: () =>
    readdirSync("/proc")
      .filter((name) => /^\d+$/u.test(name))
      .map(Number),
  signal: (pid, signal) => {
    process.kill(pid, signal);
  },
};

/** Records real process birth identities and refuses signals after PID reuse. */
export class OwnedProcesses {
  private readonly identities = new Map<number, ProcessIdentity>();
  private readonly excluded = new Set<number>();
  private readonly system: ProcessSystem;

  public constructor(system: ProcessSystem = procfsSystem) {
    this.system = system;
  }

  public exclude(pid: number): void {
    this.excluded.add(pid);
    this.identities.delete(pid);
  }

  public owns(pid: number): boolean {
    return this.identities.has(pid) && this.alive(pid);
  }

  public capture(pid: number): ProcessIdentity {
    const current = this.system.read(pid);
    if (!current) throw new Error("Owned process exited before its identity was captured.");
    const saved = this.identities.get(pid);
    if (saved && saved.startTicks !== current.startTicks) throw new Error("Owned PID was reused.");
    const identity = { pid, startTicks: current.startTicks };
    this.identities.set(pid, identity);
    return identity;
  }

  public captureDescendants(): void {
    const entries = this.system.ids().flatMap((pid) => {
      const value = this.system.read(pid);
      return value ? [value] : [];
    });
    const owned = new Set(
      [...this.identities.values()]
        .filter((identity) => this.system.read(identity.pid)?.startTicks === identity.startTicks)
        .map((identity) => identity.pid),
    );
    let changed = true;
    while (changed) {
      changed = false;
      for (const process of entries) {
        if (
          !this.excluded.has(process.pid) &&
          !owned.has(process.pid) &&
          owned.has(process.parent)
        ) {
          const current = this.system.read(process.pid);
          if (
            !current ||
            current.startTicks !== process.startTicks ||
            current.parent !== process.parent
          )
            continue;
          const saved = this.identities.get(process.pid);
          if (saved && saved.startTicks !== current.startTicks)
            throw new Error("Owned descendant PID was reused.");
          this.identities.set(process.pid, { pid: process.pid, startTicks: current.startTicks });
          owned.add(process.pid);
          changed = true;
        }
      }
    }
  }

  public alive(pid: number): boolean {
    const saved = this.identities.get(pid);
    if (!saved) throw new Error("Unrecorded process identity.");
    const current = this.system.read(pid);
    if (!current) return false;
    if (current.startTicks !== saved.startTicks)
      throw new Error("Owned PID changed; signal refused.");
    return true;
  }

  public signal(pid: number, signal: NodeJS.Signals): void {
    if (this.alive(pid)) this.system.signal(pid, signal);
  }

  public all(): ProcessIdentity[] {
    return [...this.identities.values()];
  }
}

async function lockDirectory(descriptor: FileHandle): Promise<void> {
  requireProcessIdentitySupport();
  const flock = Bun.which("flock");
  if (!flock) throw new Error("Capture locking requires the util-linux flock command.");
  // The helper locks the inherited open file description. The CLI keeps the lock until
  // it closes its descriptor or exits, including after SIGKILL. No lock file is removed.
  const conflict = 75;
  const child = Bun.spawn([flock, "-n", "-E", String(conflict), "0"], {
    stdin: descriptor.fd,
    stdout: "ignore",
    stderr: "pipe",
  });
  const [code, stderr] = await Promise.all([child.exited, new Response(child.stderr).text()]);
  if (code === conflict) throw new Error("Another capture operation is in progress.");
  if (code !== 0)
    throw new Error(
      `Could not lock the capture directory: ${stderr.trim() || `flock exited with status ${code}`}`,
    );
}

async function acquireStartLock(
  directory: string,
  lock: (descriptor: FileHandle) => Promise<void>,
): Promise<() => Promise<void>> {
  const descriptor = await open(directory, "r");
  try {
    await lock(descriptor);
    return () => descriptor.close();
  } catch (error) {
    await descriptor.close();
    throw error;
  }
}

/** Serializes capture session changes from the first read through receipt publication. */
export async function withStartLock<T>(
  directory: string,
  body: () => Promise<T>,
  lock = lockDirectory,
): Promise<T> {
  const release = await acquireStartLock(directory, lock);
  try {
    return await body();
  } finally {
    await release();
  }
}

type StartedProcess = Pick<
  ChildProcess,
  "pid" | "exitCode" | "signalCode" | "on" | "once" | "kill" | "unref"
>;

interface RecoveryIdentity {
  pid: number;
  startTicks?: string;
}

interface PublishStartedProcessOptions {
  read?: (pid: number) => ProcessEntry | undefined;
  sleep?: (milliseconds: number) => Promise<void>;
  attempts?: number;
  /** How long a SIGINT may take before cleanup escalates. Defaults to `attempts` 100 ms polls. */
  interruptMilliseconds?: number;
  /**
   * The child leads its own process group (it was spawned detached). Escalation then kills the
   * whole group, so a helper the child started cannot outlive it.
   */
  processGroup?: boolean;
  publish: (identity: ProcessIdentity) => Promise<void>;
  recover: (identity: RecoveryIdentity) => Promise<string>;
}

const isRunning = (child: StartedProcess) =>
  child.pid !== undefined && child.exitCode === null && child.signalCode === null;

const errorMessage = (error: unknown) => (error instanceof Error ? error.message : String(error));

/**
 * Resolve the spawned child's kernel identity before its ownership is detached from this process,
 * then publish the receipt that lets later commands find and stop it. If publication fails, stop
 * and await the child instead of leaving an unrecorded process running.
 */
export async function publishStartedProcess(
  child: StartedProcess,
  options: PublishStartedProcessOptions,
): Promise<ProcessIdentity> {
  const read = options.read ?? readProcess;
  const readChild = () => {
    const pid = child.pid;
    if (pid === undefined || !isRunning(child)) return undefined;
    const entry = read(pid);
    return entry?.parent === process.pid ? entry : undefined;
  };
  let identity: ProcessIdentity | undefined;
  let childError: Error | undefined;
  try {
    await Effect.runPromise(
      Effect.callback<undefined, Error>((resume) => {
        child.on("error", (error: Error) => {
          childError = error;
          resume(Effect.fail(error));
        });
        child.once("spawn", () => {
          resume(Effect.undefined);
        });
      }),
    );
    const entry = readChild();
    if (!entry) throw new Error("The capture process exited before its identity was recorded.");
    identity = { pid: entry.pid, startTicks: entry.startTicks };
    await options.publish(identity);
  } catch (error) {
    try {
      await stopStartedProcess(child, options);
    } catch (stopError) {
      const causes: unknown[] = [error, stopError];
      const details = [
        `Capture startup failed: ${errorMessage(error)}`,
        `Capture cleanup failed: ${errorMessage(stopError)}`,
      ];
      if (childError && childError !== error) {
        causes.push(childError);
        details.push(`Child process error: ${errorMessage(childError)}`);
      }
      try {
        const pid = child.pid;
        if (pid !== undefined && isRunning(child)) {
          const recovery: RecoveryIdentity = identity ?? { pid };
          if (recovery.startTicks === undefined) {
            try {
              const entry = readChild();
              if (entry) recovery.startTicks = entry.startTicks;
            } catch (readError) {
              causes.push(readError);
              details.push(`Could not recover the process start time: ${errorMessage(readError)}`);
            }
          }
          try {
            details.push(`Recovery receipt: ${await options.recover(recovery)}`);
          } catch (recoveryError) {
            causes.push(recoveryError);
            details.push(
              `Could not write a recovery receipt for PID ${pid} (start time ${recovery.startTicks ?? "unknown"}): ${errorMessage(recoveryError)}`,
            );
          }
        }
      } finally {
        child.unref();
      }
      throw new AggregateError(causes, details.join("\n"), { cause: stopError });
    }
    throw error;
  }
  child.unref();
  return identity;
}

/** True while a live process remains in the group; zombies awaiting their reaper do not count. */
function groupRunning(group: number): boolean {
  for (const name of readdirSync("/proc")) {
    if (!/^\d+$/u.test(name)) continue;
    let value: string;
    try {
      value = readFileSync(`/proc/${name}/stat`, "utf8");
    } catch (error) {
      if (errorCode(error) === "ENOENT" || errorCode(error) === "ESRCH") continue;
      throw error;
    }
    const fields = value.slice(value.lastIndexOf(")") + 2).split(" ");
    if (fields[0] !== "Z" && Number(fields[2]) === group) return true;
  }
  return false;
}

async function stopStartedProcess(
  child: StartedProcess,
  options: Pick<
    PublishStartedProcessOptions,
    "sleep" | "attempts" | "interruptMilliseconds" | "processGroup"
  >,
): Promise<void> {
  const sleep = options.sleep ?? ((milliseconds: number) => Bun.sleep(milliseconds));
  const attempts = options.attempts ?? 20;
  const interruptAttempts =
    options.interruptMilliseconds === undefined
      ? attempts
      : Math.max(1, Math.ceil(options.interruptMilliseconds / 100));
  let signalError: unknown;
  if (isRunning(child)) {
    try {
      child.kill("SIGINT");
    } catch (error) {
      signalError = error;
    }
    for (let attempt = 0; attempt < interruptAttempts && isRunning(child); attempt++) {
      await sleep(100);
    }
  }
  const pid = child.pid;
  const group = options.processGroup === true && pid !== undefined;
  const stillRunning = () => isRunning(child) || (group && groupRunning(pid));
  // A leader can exit on SIGINT while a helper it started keeps running.
  if (!stillRunning()) return;
  try {
    if (group) process.kill(-pid, "SIGKILL");
    else child.kill("SIGKILL");
  } catch (error) {
    signalError = error;
  }
  for (let attempt = 0; attempt < attempts && stillRunning(); attempt++) {
    await sleep(50);
  }
  if (stillRunning())
    throw new Error(
      `Capture process ${child.pid} did not stop after SIGKILL.${signalError === undefined ? "" : ` ${errorMessage(signalError)}`}`,
      { cause: signalError },
    );
}

/** Verify the saved null-sink module ID using pactl's explicit short-format columns. */
export function requireOwnedSilentModule(output: string, id: number, moduleArgs: string): void {
  if (!Number.isSafeInteger(id) || id < 1) throw new Error("Invalid owned audio module ID.");
  const matches = output
    .split("\n")
    .map((line) => line.split("\t"))
    .filter((fields) => fields[0] === String(id));
  const [module] = matches;
  if (matches.length !== 1 || module?.[1] !== "module-null-sink" || module[2] !== moduleArgs) {
    throw new Error("Owned audio module identity changed; unload refused.");
  }
}
