import { createHash } from "node:crypto";
import { existsSync } from "node:fs";
import { mkdir, open, readFile, readdir, readlink, rm, writeFile } from "node:fs/promises";
import { homedir, tmpdir, userInfo } from "node:os";
import { join } from "node:path";
import { Record, Schema } from "effect";
import { encodeIndentedJson, errorCode, parseJson } from "../guards.ts";
import { root } from "../model.ts";

/**
 * Sessions in different worktrees share this host. BedrockOnLinux runs one client per Wine prefix,
 * a Bedrock server install runs one server on its configured port, and two services cannot bind the
 * same port. Parallel sessions used to find another worktree's process on these, or start a second
 * one that knocked theirs out. A lease names the process that holds a resource, so a launch stops
 * with that owner instead.
 */
const HolderSchema = Schema.Struct({
  resource: Schema.String,
  pid: Schema.Finite,
  worktree: Schema.String,
  purpose: Schema.String,
  since: Schema.String,
});
export type LeaseHolder = typeof HolderSchema.Type;

/** Leases live in the user's runtime directory, so a reboot clears them with the processes. */
function leaseDirectory(env: NodeJS.ProcessEnv = process.env): string {
  return join(
    env["XDG_RUNTIME_DIR"] ?? join(tmpdir(), `stackanvil-${userInfo().username}`),
    "stackanvil",
    "leases",
  );
}

/** Names the Wine prefix that a BedrockOnLinux client with this environment uses. */
export function nativeClientResource(env: NodeJS.ProcessEnv = process.env): string {
  const home = env["BOL_HOME"] ?? join(homedir(), ".local", "share", "bedrock-on-linux");
  return `native-client:${env["BOL_WINEPREFIX"] ?? join(home, "compatdata", "pfx")}`;
}

const leasePath = (directory: string, resource: string) =>
  join(directory, `${createHash("sha256").update(resource).digest("hex").slice(0, 16)}.json`);

function alive(pid: number): boolean {
  try {
    process.kill(pid, 0);
    return true;
  } catch (error) {
    // EPERM means that the process exists but belongs to another user.
    return errorCode(error) === "EPERM";
  }
}

async function readHolder(path: string): Promise<LeaseHolder | undefined> {
  try {
    return parseJson(HolderSchema, await readFile(path, "utf8"));
  } catch {
    return undefined;
  }
}

function describe(holder: LeaseHolder): string {
  return `process ${holder.pid} from ${holder.worktree} (${holder.purpose}) since ${holder.since}`;
}

/** Reads a process's arguments, parent, and environment from /proc, or undefined if it ended. */
async function processInfo(pid: number) {
  try {
    const base = join("/proc", String(pid));
    const args = (await readFile(join(base, "cmdline"), "utf8")).split("\0");
    const stat = await readFile(join(base, "stat"), "utf8");
    // The command name in parentheses can contain spaces, so read the fields after it.
    const parent = Number(stat.slice(stat.lastIndexOf(")") + 2).split(" ")[1]);
    const environ = await readFile(join(base, "environ"), "utf8").catch(() => "");
    const env = Record.fromEntries(
      environ
        .split("\0")
        .filter((entry) => entry.includes("="))
        .map((entry) => [entry.slice(0, entry.indexOf("=")), entry.slice(entry.indexOf("=") + 1)]),
    );
    const cwd = await readlink(join(base, "cwd")).catch(() => "unknown");
    return { args, parent, env, cwd };
  } catch {
    return undefined;
  }
}

/** Walks a process's ancestors and reports whether one of them is in `pids`. */
async function descendsFrom(pid: number, pids: readonly number[]): Promise<boolean> {
  let ancestor: number | undefined = pid;
  while (ancestor !== undefined && ancestor > 1) {
    if (pids.includes(ancestor)) return true;
    ancestor = (await processInfo(ancestor))?.parent;
  }
  return false;
}

/** Lists this user's processes that `matches` selects, with their working directories. */
export async function findProcesses(
  matches: (info: NonNullable<Awaited<ReturnType<typeof processInfo>>>, pid: number) => boolean,
  except: readonly number[] = [],
): Promise<{ pid: number; cwd: string; command: string }[]> {
  if (!existsSync("/proc")) return [];
  const found: { pid: number; cwd: string; command: string }[] = [];
  for (const name of await readdir("/proc")) {
    const pid = Number(name);
    if (!Number.isSafeInteger(pid) || pid === process.pid) continue;
    const info = await processInfo(pid);
    if (!info || !matches(info, pid) || (await descendsFrom(pid, except))) continue;
    found.push({ pid, cwd: info.cwd, command: info.args.filter(Boolean).join(" ") });
  }
  return found;
}

/** Selects the processes that use `resource` and that a lease can miss, such as one started by hand. */
function resourceUser(resource: string) {
  if (resource.startsWith("native-client:"))
    return (info: { args: string[]; env: NodeJS.ProcessEnv }) => {
      const launcher = info.args.findIndex((arg) => arg.endsWith("bedrock-on-linux"));
      return (
        launcher !== -1 &&
        info.args[launcher + 1] === "play" &&
        nativeClientResource(info.env) === resource
      );
    };
  if (resource.startsWith("bedrock-server:")) {
    const program = join(resource.slice("bedrock-server:".length), "bedrock_server");
    return (info: { args: string[]; cwd: string }) =>
      info.args[0] === program ||
      (info.args[0] === "./bedrock_server" && join(info.cwd, "bedrock_server") === program);
  }
  // A port in use fails the bind check that follows its lease.
  return undefined;
}

/** A held lease. Transfer it to the launched process, which then holds it until it exits. */
export interface Lease {
  transfer: (pid: number) => Promise<void>;
  /** Releases the lease while this process still holds it, for example after a failed launch. */
  release: () => Promise<void>;
}

function heldLease(path: string, initial: LeaseHolder): Lease {
  let holder = initial;
  return {
    transfer: async (pid) => {
      holder = { ...holder, pid };
      await writeFile(path, encodeIndentedJson(holder), { mode: 0o600 });
    },
    release: async () => {
      if ((await readHolder(path))?.pid === holder.pid) await rm(path, { force: true });
    },
  };
}

/**
 * Takes the lease on `resource` for this process, or returns the live process that holds it.
 * A lease whose process ended is taken over.
 */
export async function tryClaimLease(
  resource: string,
  purpose: string,
  directory = leaseDirectory(),
): Promise<Lease | LeaseHolder> {
  await mkdir(directory, { recursive: true, mode: 0o700 });
  const path = leasePath(directory, resource);
  const holder: LeaseHolder = {
    resource,
    pid: process.pid,
    worktree: root,
    purpose,
    since: new Date().toISOString(),
  };
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const handle = await open(path, "wx", 0o600);
      try {
        await handle.write(encodeIndentedJson(holder));
      } finally {
        await handle.close();
      }
      const matches = resourceUser(resource);
      const untracked = matches ? await findProcesses(matches, [process.pid]) : [];
      if (untracked.length > 0) {
        await rm(path, { force: true });
        throw new Error(
          `${resource} is in use without a lease: ${untracked
            .map(({ pid, cwd }) => `process ${pid} in ${cwd}`)
            .join(", ")}. Wait for it, or stop it if your session started it.`,
        );
      }
      return heldLease(path, holder);
    } catch (error) {
      if (errorCode(error) !== "EEXIST") throw error;
    }
    const current = await readHolder(path);
    if (current && alive(current.pid)) return current;
    await rm(path, { force: true });
  }
  throw new Error(`Could not take the lease on ${resource}. Try again.`);
}

/** Takes the lease on `resource` for this process, or fails and names the process that holds it. */
export async function claimLease(
  resource: string,
  purpose: string,
  directory = leaseDirectory(),
): Promise<Lease> {
  const lease = await tryClaimLease(resource, purpose, directory);
  if ("transfer" in lease) return lease;
  throw new Error(
    `${resource} is held by ${describe(lease)}. Wait for it to finish, or stop it if your session started it. bun run lab leases lists every holder.`,
  );
}

/** Lists the live leases and removes those whose process ended. */
export async function listLeases(directory = leaseDirectory()): Promise<LeaseHolder[]> {
  if (!existsSync(directory)) return [];
  const holders: LeaseHolder[] = [];
  for (const name of await readdir(directory)) {
    const path = join(directory, name);
    const holder = await readHolder(path);
    if (holder && alive(holder.pid)) holders.push(holder);
    else await rm(path, { force: true });
  }
  return holders;
}

/** Runs `launch` under the lease on `resource` and transfers it to the started process. */
export async function launchUnderLease<T extends { pid: number }>(
  resource: string,
  purpose: string,
  launch: () => T | Promise<T>,
): Promise<T> {
  const lease = await claimLease(resource, purpose);
  try {
    const started = await launch();
    await lease.transfer(started.pid);
    return started;
  } catch (error) {
    await lease.release();
    throw error;
  }
}
