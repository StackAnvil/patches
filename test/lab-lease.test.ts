import { afterAll, expect, test } from "bun:test";
import { spawn } from "node:child_process";
import { createSocket } from "node:dgram";
import { mkdir, mkdtemp, readFile, rm, symlink, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { leasePorts } from "../src/integration/ports.ts";
import { displayClients } from "../src/lab/display.ts";
import { claimLease, listLeases, nativeClientResource } from "../src/lab/lease.ts";

const directories: string[] = [];
const processes: number[] = [];
afterAll(async () => {
  for (const pid of processes) {
    try {
      process.kill(pid, "SIGKILL");
    } catch {
      // The process already ended.
    }
  }
  await Promise.all(directories.map((path) => rm(path, { recursive: true, force: true })));
});

async function scratch() {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-lease-"));
  directories.push(directory);
  return directory;
}

function sleeper(): number {
  const child = spawn("sleep", ["60"], { stdio: "ignore" });
  if (!child.pid) throw new Error("sleep did not start");
  processes.push(child.pid);
  return child.pid;
}

/** Starts `command` in the background of a shell that exits, so the test is not its ancestor. */
async function stray(command: string[], env: NodeJS.ProcessEnv = process.env): Promise<number> {
  const starter = spawn("sh", ["-c", '"$@" >/dev/null 2>&1 & echo $!', "stray", ...command], {
    env,
    stdio: ["ignore", "pipe", "ignore"],
  });
  const pid = Number((await new Response(starter.stdout as never).text()).trim());
  if (!Number.isSafeInteger(pid) || pid <= 1) throw new Error("Missing stray process ID");
  processes.push(pid);
  // The shell can print the PID before the child has executed the requested program.
  const deadline = Date.now() + 2000;
  while (Date.now() < deadline) {
    const args = await readFile(`/proc/${pid}/cmdline`, "utf8");
    if (args === command.join("\0") + "\0") return pid;
    await Bun.sleep(10);
  }
  throw new Error(`Process ${pid} did not start ${command[0]}`);
}

test("a native client lease names its holder until the client exits", async () => {
  const directory = await scratch();
  const resource = nativeClientResource({ BOL_HOME: join(directory, "bol") });
  const lease = await claimLease(resource, "first session", directory);
  const client = sleeper();
  await lease.transfer(client);

  await expect(claimLease(resource, "second session", directory)).rejects.toThrow(
    `held by process ${client}`,
  );
  expect((await listLeases(directory)).map(({ purpose }) => purpose)).toEqual(["first session"]);

  process.kill(client, "SIGKILL");
  await Bun.sleep(100);
  const next = await claimLease(resource, "second session", directory);
  expect((await listLeases(directory)).map(({ purpose }) => purpose)).toEqual(["second session"]);
  await next.release();
  expect(await listLeases(directory)).toEqual([]);
});

test("a lease refuses a native client that another tool started without one", async () => {
  const directory = await scratch();
  const home = join(directory, "bol");
  const pid = await stray(["sh", "-c", "sleep 60; :", "stray/bedrock-on-linux", "play"], {
    ...process.env,
    BOL_HOME: home,
  });

  await expect(
    claimLease(nativeClientResource({ BOL_HOME: home }), "session", directory),
  ).rejects.toThrow(`in use without a lease: process ${pid}`);
});

test("a Bedrock server install that runs without a lease cannot be leased", async () => {
  const directory = await scratch();
  const home = join(directory, "server");
  await mkdir(home);
  // A multicall sleep binary can dispatch on argv[0] and exit when named bedrock_server.
  const program = join(home, "bedrock_server");
  await symlink(process.execPath, program);
  const pid = await stray([program, "-e", "await Bun.sleep(60_000)"]);

  await expect(claimLease(`bedrock-server:${home}`, "lab server", directory)).rejects.toThrow(
    `in use without a lease: process ${pid}`,
  );
  await expect(
    claimLease(`bedrock-server:${join(directory, "other")}`, "lab server", directory),
  ).resolves.toBeDefined();
});

test("a port pick skips ports that another session leased or bound", async () => {
  const directory = await scratch();
  const elsewhere = await scratch();
  const real = () => leasePorts("udp", "fresh", 1, undefined, elsewhere);
  const leased = await leasePorts("udp", "first session", 1, real, directory);
  const bound = createSocket("udp4");
  await new Promise<void>((resolve) => {
    bound.bind(0, "127.0.0.1", resolve);
  });
  const busy = bound.address().port;
  const picks = [leased - 1, busy];
  try {
    // A Bedrock server pair that starts below the leased port overlaps it.
    const port = await leasePorts(
      "udp",
      "Bedrock server",
      2,
      async () => picks.shift() ?? real(),
      directory,
    );
    expect([leased - 1, busy]).not.toContain(port);
    expect([leased, busy]).not.toContain(port + 1);
    expect((await listLeases(directory)).map(({ purpose }) => purpose).toSorted()).toEqual([
      "Bedrock server",
      "Bedrock server",
      "first session",
    ]);
  } finally {
    bound.close();
  }
});

test("display stop counts a client that another session left on the display", async () => {
  const directory = await scratch();
  const display = join(directory, "wayland-1");
  await writeFile(display, "");
  const pid = await stray(["sleep", "60"], { ...process.env, WAYLAND_DISPLAY: display });
  const state = {
    backend: "wayland" as const,
    pid: 1,
    display,
    runtime: directory,
    socket: join(directory, "sway.sock"),
  };

  expect((await displayClients(state)).map((client) => client.pid)).toEqual([pid]);
  process.kill(pid, "SIGKILL");
  await Bun.sleep(100);
  expect(await displayClients(state)).toEqual([]);
});
