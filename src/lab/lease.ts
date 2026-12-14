import { createHash } from "node:crypto";
import { existsSync } from "node:fs";
import { mkdir, open, readFile, readdir, readlink, rm, writeFile } from "node:fs/promises";
import { homedir, tmpdir, userInfo } from "node:os";
import { join } from "node:path";
import { Record, Schema } from "effect";
import { encodeIndentedJson, errorCode, parseJson } from "../guards.ts";
import { root } from "../model.ts";

/**
 * BedrockOnLinux runs one client per Wine prefix. Parallel sessions on this host used to find a
 * client from another worktree running, or start a second one that knocked theirs out. A lease
 * names the process that holds a prefix, so a launch stops with that owner instead.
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

/**
 * Finds BedrockOnLinux clients for `resource` that no live lease covers, such as one started by
 * hand or by an older tool. Each is reported with its working directory, which names its worktree.
 */
async function untrackedClients(resource: string, leased: readonly number[]) {
  if (!existsSync("/proc")) return [];
  const found: { pid: number; cwd: string }[] = [];
  for (const name of await readdir("/proc")) {
    const pid = Number(name);
    if (!Number.isSafeInteger(pid) || pid === process.pid) continue;
    const info = await processInfo(pid);
    if (!info) continue;
    const launcher = info.args.findIndex((arg) => arg.endsWith("bedrock-on-linux"));
    if (launcher === -1 || info.args[launcher + 1] !== "play") continue;
    if (nativeClientResource(info.env) !== resource) continue;
    let ancestor: number | undefined = pid;
    while (ancestor !== undefined && ancestor > 1 && !leased.includes(ancestor))
      ancestor = (await processInfo(ancestor))?.parent;
    if (ancestor === undefined || ancestor <= 1) found.push({ pid, cwd: info.cwd });
  }
  return found;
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
 * Takes the lease on `resource` for this process, or fails and names the process that holds it.
 * A lease whose process ended is taken over.
 */
export async function claimLease(
  resource: string,
  purpose: string,
  directory = leaseDirectory(),
): Promise<Lease> {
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
      const untracked = await untrackedClients(resource, [process.pid]);
      if (untracked.length > 0) {
        await rm(path, { force: true });
        throw new Error(
          `A BedrockOnLinux client for ${resource} runs without a lease: ${untracked
            .map(({ pid, cwd }) => `process ${pid} in ${cwd}`)
            .join(", ")}. Wait for it, or stop it if your session started it.`,
        );
      }
      return heldLease(path, holder);
    } catch (error) {
      if (errorCode(error) !== "EEXIST") throw error;
    }
    const current = await readHolder(path);
    if (current && alive(current.pid))
      throw new Error(
        `${resource} is held by ${describe(current)}. Wait for it to finish, or stop it if your session started it. bun run lab leases lists every holder.`,
      );
    await rm(path, { force: true });
  }
  throw new Error(`Could not take the lease on ${resource}. Try again.`);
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
