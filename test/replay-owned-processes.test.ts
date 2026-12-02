import { expect, test } from "bun:test";
import { ChildProcess, spawn } from "node:child_process";
import { randomUUID } from "node:crypto";
import { tmpdir } from "node:os";
import { join } from "node:path";
import {
  requireOwnedSilentModule,
  OwnedProcesses,
  publishStartedProcess,
  readProcess,
  requireProcessIdentitySupport,
  type ProcessEntry,
  type ProcessIdentity,
} from "../src/replay/owned-processes.ts";
import { expectRejection } from "./helpers/expect-rejection.ts";

function fixture() {
  const processes = new Map<number, ProcessEntry>([
    [10, { pid: 10, parent: 1, startTicks: "100" }],
    [20, { pid: 20, parent: 10, startTicks: "200" }],
    [30, { pid: 30, parent: 20, startTicks: "300" }],
    [40, { pid: 40, parent: 1, startTicks: "400" }],
  ]);
  const signals: { pid: number; signal: NodeJS.Signals }[] = [];
  const owned = new OwnedProcesses({
    read: (pid) => processes.get(pid),
    ids: () => [...processes.keys()],
    signal: (pid, signal) => {
      signals.push({ pid, signal });
    },
  });
  owned.capture(10);
  return { owned, processes, signals };
}

test("captures actual descendant identities while preserving unrelated and separately owned display processes", () => {
  const { owned, signals } = fixture();
  owned.exclude(30);
  owned.captureDescendants();
  for (const process of owned.all()) owned.signal(process.pid, "SIGTERM");
  expect(signals).toEqual([
    { pid: 10, signal: "SIGTERM" },
    { pid: 20, signal: "SIGTERM" },
  ]);
  expect(() => owned.signal(40, "SIGTERM")).toThrow();
});

test("ignores exited owners and refuses a reused PID at the immediate signal boundary", () => {
  const { owned, processes, signals } = fixture();
  owned.captureDescendants();
  processes.delete(20);
  owned.signal(20, "SIGTERM");
  processes.set(30, { pid: 30, parent: 1, startTicks: "999" });
  expect(() => owned.signal(30, "SIGTERM")).toThrow();
  expect(() => owned.capture(30)).toThrow();
  expect(signals).toHaveLength(0);
});

test("does not adopt descendants of a reused owner", () => {
  const { owned, processes, signals } = fixture();
  processes.set(10, { pid: 10, parent: 1, startTicks: "new" });
  owned.captureDescendants();
  expect(owned.all()).toEqual([{ pid: 10, startTicks: "100" }]);
  expect(() => owned.signal(10, "SIGTERM")).toThrow();
  expect(signals).toHaveLength(0);
});

test("a started process is detached only after its receipt records the resolved identity", async () => {
  const processes = new Map<number, ProcessEntry>([
    [50, { pid: 50, parent: process.pid, startTicks: "500" }],
  ]);
  const events: string[] = [];
  let published: ProcessIdentity | undefined;
  const child = Object.assign(new ChildProcess(), {
    pid: 50,
    unref: () => {
      events.push("unref");
    },
  });
  queueMicrotask(() => child.emit("spawn"));
  const identity = await publishStartedProcess(child, {
    read: (pid) => {
      events.push(`read:${pid}`);
      return processes.get(pid);
    },
    publish: (value) => {
      published = value;
      events.push("publish");
      return Promise.resolve();
    },
    recover: () => Promise.reject(new Error("Successful startup needs no recovery.")),
  });
  expect(identity).toEqual({ pid: 50, startTicks: "500" });
  expect(published).toEqual(identity);
  expect(events).toEqual(["read:50", "publish", "unref"]);
});

test("a spawn error is returned to capture startup before any receipt is written", async () => {
  const missing = join(tmpdir(), `stackanvil-missing-${randomUUID()}`);
  const child = spawn(missing, [], { stdio: "ignore" });
  const error = await expectRejection(
    publishStartedProcess(child, {
      publish: () => Promise.reject(new Error("Nothing spawned to publish.")),
      recover: () => Promise.reject(new Error("Nothing spawned to recover.")),
    }),
    missing,
  );
  expect(error).toHaveProperty("code", "ENOENT");
});

test("a process identity read failure still rolls back the spawned child", async () => {
  const signals: NodeJS.Signals[] = [];
  const child = Object.assign(new ChildProcess(), {
    pid: 51,
    kill: (signal: NodeJS.Signals) => {
      signals.push(signal);
      Object.assign(child, { signalCode: signal });
      return true;
    },
  });
  queueMicrotask(() => child.emit("spawn"));
  await expectRejection(
    publishStartedProcess(child, {
      read: () => {
        throw new Error("Cannot read process status.");
      },
      publish: () => Promise.reject(new Error("No process identity to publish.")),
      recover: () => Promise.reject(new Error("The process already exited.")),
    }),
    "Cannot read process status.",
  );
  expect(signals).toEqual(["SIGINT"]);
});

test("a surviving child gets a recovery receipt before detachment and reports both failures", async () => {
  const events: string[] = [];
  const child = Object.assign(new ChildProcess(), {
    pid: 52,
    kill: (signal: NodeJS.Signals) => {
      events.push(signal);
      return true;
    },
    unref: () => {
      events.push("unref");
    },
  });
  queueMicrotask(() => child.emit("spawn"));
  const failure = await expectRejection(
    publishStartedProcess(child, {
      read: (pid) => ({ pid, parent: process.pid, startTicks: "520" }),
      attempts: 1,
      sleep: () => Promise.resolve(),
      publish: () => Promise.reject(new Error("session.json could not be written")),
      recover: async (identity) => {
        expect(identity).toEqual({ pid: 52, startTicks: "520" });
        await Promise.resolve();
        events.push("recovery saved");
        return "proxy.recovery.json";
      },
    }),
    "session.json could not be written",
  );
  expect(failure).toBeInstanceOf(AggregateError);
  expect(failure).toHaveProperty("message", expect.stringContaining("did not stop after SIGKILL"));
  expect(failure).toHaveProperty("message", expect.stringContaining("proxy.recovery.json"));
  expect(events).toEqual(["SIGINT", "SIGKILL", "recovery saved", "unref"]);
});

test("a failed recovery write still detaches the child and reports its last known identity", async () => {
  let detached = false;
  const child = Object.assign(new ChildProcess(), {
    pid: 53,
    kill: () => true,
    unref: () => {
      detached = true;
    },
  });
  queueMicrotask(() => child.emit("spawn"));
  const failure = await expectRejection(
    publishStartedProcess(child, {
      read: (pid) => ({ pid, parent: process.pid, startTicks: "530" }),
      attempts: 1,
      sleep: () => Promise.resolve(),
      publish: () => Promise.reject(new Error("session.json could not be written")),
      recover: () => Promise.reject(new Error("no space left")),
    }),
    "session.json could not be written",
  );
  expect(failure).toHaveProperty("message", expect.stringContaining("did not stop after SIGKILL"));
  expect(failure).toHaveProperty(
    "message",
    expect.stringContaining("PID 53 (start time 530): no space left"),
  );
  expect(detached).toBe(true);
});

// Background commands in a non-interactive shell ignore SIGINT, like an encoder still finalizing.
for (const [leader, script] of [
  ["a leader that also ignores interrupts", "trap '' INT; sleep 30 & echo $!; wait"],
  ["a leader that exits on interrupt", "sleep 30 & echo $!; wait"],
] as const) {
  test.skipIf(process.platform !== "linux")(
    `failed startup cleanup stops a helper that ignores interrupts with ${leader}`,
    async () => {
      const child = spawn("sh", ["-c", script], {
        detached: true,
        stdio: ["ignore", "pipe", "ignore"],
      });
      const helper = new Promise<number>((resolve) => {
        child.stdout.once("data", (chunk: Buffer) => {
          resolve(Number(chunk.toString().trim()));
        });
      });
      await expectRejection(
        publishStartedProcess(child, {
          interruptMilliseconds: 200,
          processGroup: true,
          publish: async () => {
            await helper;
            throw new Error("session.json could not be written");
          },
          recover: () => Promise.resolve("unused"),
        }),
        "session.json could not be written",
      );
      // A killed helper can stay a zombie until its new parent reaps it; it no longer runs.
      expect(readProcess(await helper)).toBeUndefined();
    },
  );
}

test("live process tracking rejects platforms without /proc", () => {
  expect(() => {
    requireProcessIdentitySupport("win32", true);
  }).toThrow("unsupported");
  expect(() => {
    requireProcessIdentitySupport("linux", false);
  }).toThrow("unsupported");
  expect(() => {
    requireProcessIdentitySupport("linux", true);
  }).not.toThrow();
});

test("unloads only the saved null-sink module identity in the actual pactl short protocol", () => {
  const id = 536870918;
  const args =
    "sink_name=stackanvil_silent_0123456789ab sink_properties=device.description=StackAnvil-Silent";
  const owned = `${id}\tmodule-null-sink\t${args}\t\n`;
  requireOwnedSilentModule(`7\tmodule-native-protocol-tcp\tport=4713\n${owned}`, id, args);
  for (const output of [
    owned.replace(String(id), "8"),
    owned.replace("module-null-sink", "module-loopback"),
    owned.replace("0123456789ab", "ba9876543210"),
    owned.replace("StackAnvil-Silent", "Other-Sink"),
    owned + owned,
  ]) {
    expect(() => requireOwnedSilentModule(output, id, args)).toThrow();
  }
});
