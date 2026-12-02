import { expect, test } from "bun:test";
import { ChildProcess } from "node:child_process";
import {
  link,
  mkdir,
  mkdtemp,
  readFile,
  readdir,
  rm,
  stat,
  writeFile,
  type FileHandle,
} from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import {
  ownedProcessAlive,
  stopCaptureSession,
  writeCaptureReceipt,
} from "../src/capture/processes.ts";
import {
  publishStartedProcess,
  withStartLock,
  type ProcessEntry,
} from "../src/replay/owned-processes.ts";
import { expectRejection } from "./helpers/expect-rejection.ts";

test("capture stop still stops the proxy when a video cannot finalize", async () => {
  const stopped: string[] = [];
  const error = await expectRejection(
    stopCaptureSession(
      [
        async () => {
          throw new Error("Video did not finalize.");
        },
        async () => {
          stopped.push("java video");
        },
      ],
      async () => {
        stopped.push("proxy");
      },
    ),
  );
  expect(error).toEqual(new Error("Video did not finalize."));
  expect(stopped).toEqual(["java video", "proxy"]);
});

test("a saved PID is signalled only while its kernel start time matches", () => {
  const processes = new Map<number, ProcessEntry>([
    [42, { pid: 42, parent: 1, startTicks: "900" }],
  ]);
  const read = (pid: number) => processes.get(pid);
  expect(ownedProcessAlive(42, "900", read)).toBe(true);
  // After a reboot or a long session, another process can reuse the saved PID.
  expect(ownedProcessAlive(42, "100", read)).toBe(false);
  expect(ownedProcessAlive(7, "900", read)).toBe(false);
  // Sessions saved before start times were recorded cannot prove ownership.
  expect(ownedProcessAlive(42, undefined, read)).toBe(false);
});

test("a failed receipt publication stops and awaits the spawned capture process", async () => {
  const signals: NodeJS.Signals[] = [];
  const publishError = new Error("session.json could not be written");
  const child = Object.assign(new ChildProcess(), {
    pid: 77,
    kill: (signal: NodeJS.Signals) => {
      signals.push(signal);
      if (signal === "SIGKILL") Object.assign(child, { signalCode: signal });
      return true;
    },
  });
  queueMicrotask(() => child.emit("spawn"));
  const error = await expectRejection(
    publishStartedProcess(child, {
      read: (pid) => ({ pid, parent: process.pid, startTicks: "770" }),
      sleep: () => Promise.resolve(),
      publish: () => Promise.reject(publishError),
      recover: () => Promise.reject(new Error("The process already exited.")),
    }),
  );
  expect(error).toBe(publishError);
  expect(signals).toEqual(["SIGINT", "SIGKILL"]);
});

test("competing capture operations exclude each other and release the lock", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-capture-start-"));
  const holding = Promise.withResolvers<void>();
  const enteredFirst = Promise.withResolvers<void>();
  let owner: FileHandle | undefined;
  // Linux runs the actual flock. Windows models exclusion on the same handle lifetime.
  const lock =
    process.platform === "linux"
      ? undefined
      : (descriptor: FileHandle) => {
          if (owner && owner.fd !== -1)
            return Promise.reject(new Error("Another capture operation is in progress."));
          owner = descriptor;
          return Promise.resolve();
        };
  let starts = 0;
  const followup = () => {
    starts++;
    return Promise.resolve();
  };
  try {
    const first = withStartLock(
      directory,
      async () => {
        starts++;
        enteredFirst.resolve();
        await holding.promise;
      },
      lock,
    );
    try {
      await Promise.race([enteredFirst.promise, first]);
      await expectRejection(withStartLock(directory, followup, lock), "in progress");
      expect(starts).toBe(1);
    } finally {
      holding.resolve();
      await first;
    }
    await withStartLock(directory, followup, lock);
    expect(starts).toBe(2);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("a new capture receipt replaces the whole file and keeps existing readers on the old receipt", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-receipt-"));
  const path = join(directory, "session.json");
  const existingReceipt = join(directory, "old-session.json");
  try {
    await writeCaptureReceipt(path, { proxyPid: 77 });
    await link(path, existingReceipt);
    await writeCaptureReceipt(path, { proxyPid: 88 });
    expect(await Bun.file(path).json()).toEqual({ proxyPid: 88 });
    expect(await Bun.file(existingReceipt).json()).toEqual({ proxyPid: 77 });
    if (process.platform !== "win32") expect((await stat(path)).mode & 0o777).toBe(0o600);
    expect((await readdir(directory)).sort()).toEqual(["old-session.json", "session.json"]);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("a rejected capture receipt rename preserves the destination and removes the temporary file", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-receipt-"));
  const path = join(directory, "current.json");
  const existing = join(path, "preserved");
  try {
    await mkdir(path);
    await writeFile(existing, "existing data");
    await expectRejection(writeCaptureReceipt(path, { id: "new" }));
    expect(await readFile(existing, "utf8")).toBe("existing data");
    expect(await readdir(directory)).toEqual(["current.json"]);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
