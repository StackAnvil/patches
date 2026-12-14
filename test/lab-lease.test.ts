import { afterAll, expect, test } from "bun:test";
import { spawn } from "node:child_process";
import { mkdtemp, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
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
  // The inner shell outlives its parent, so no lease holder is among its ancestors.
  const starter = spawn(
    "sh",
    ["-c", 'sh -c "sleep 60; :" stray/bedrock-on-linux play >/dev/null 2>&1 & echo $!'],
    { env: { ...process.env, BOL_HOME: home }, stdio: ["ignore", "pipe", "ignore"] },
  );
  const pid = Number((await new Response(starter.stdout as never).text()).trim());
  processes.push(pid);

  await expect(
    claimLease(nativeClientResource({ BOL_HOME: home }), "session", directory),
  ).rejects.toThrow(`runs without a lease: process ${pid}`);
});
