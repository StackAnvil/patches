import { expect, spyOn, test } from "bun:test";
import * as fs from "node:fs";
import * as fsPromises from "node:fs/promises";
import * as net from "node:net";
import type { Socket } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Cause, Effect, Exit, Fiber } from "effect";
import { TestClock } from "effect/testing";
import { mainEffect } from "../src/lab/cli.ts";
import { clickPointerEffect, withNamedQmpEffect, withQmpEffect } from "../src/lab/qmp.ts";
import { root } from "../src/model.ts";

interface Request {
  id: number;
  execute: string;
  arguments?: { events?: { type: string; data: { button?: string; down?: boolean } }[] };
}

async function fixture(
  run: (path: string, commands: string[]) => Promise<void>,
  handle: (request: Request, reply: (result?: unknown) => void) => void = (_request, reply) =>
    reply(),
) {
  const directory =
    process.platform === "win32"
      ? undefined
      : await fsPromises.mkdtemp(join(tmpdir(), "qmp-effect-"));
  const path = directory
    ? join(directory, "qmp.sock")
    : `\\\\.\\pipe\\stackanvil-qmp-${crypto.randomUUID()}`;
  const sockets = new Set<Socket>();
  const commands: string[] = [];
  const server = net.createServer((socket) => {
    sockets.add(socket);
    socket.on("error", () => {});
    socket.on("close", () => sockets.delete(socket));
    socket.write(JSON.stringify({ QMP: { version: {} } }) + "\n");
    let buffer = "";
    socket.on("data", (chunk) => {
      buffer += chunk.toString();
      let end: number;
      while ((end = buffer.indexOf("\n")) >= 0) {
        const command: Request = JSON.parse(buffer.slice(0, end));
        buffer = buffer.slice(end + 1);
        commands.push(command.execute);
        handle(
          command,
          (result = command.execute === "query-name" ? { name: "owned" } : command.arguments) => {
            socket.write(JSON.stringify({ event: "UNRELATED" }) + "\n");
            socket.write(
              JSON.stringify({
                id: command.id,
                return: result,
              }) + "\n",
            );
          },
        );
      }
    });
  });
  try {
    await new Promise<void>((resolve, reject) => {
      server.once("error", reject);
      server.listen(path, resolve);
    });
    await run(path, commands);
  } finally {
    for (const socket of sockets) socket.destroy();
    await new Promise<void>((resolve) => server.close(() => resolve()));
    if (directory) await fsPromises.rm(directory, { recursive: true, force: true });
  }
}

test("QMP handshakes and correlates concurrent replies despite interleaved events", () =>
  fixture(async (path, commands) => {
    const values = await Effect.runPromise(
      withNamedQmpEffect(path, "owned", (command) =>
        Effect.all([command("first", { value: 1 }), command("second", { value: 2 })], {
          concurrency: 2,
        }),
      ),
    );
    expect(values).toEqual([{ value: 1 }, { value: 2 }]);
    expect(commands.slice(0, 2)).toEqual(["qmp_capabilities", "query-name"]);
  }));

test("identity mismatch sends no guest action", () =>
  fixture(async (path, commands) => {
    await expect(
      Effect.runPromise(withNamedQmpEffect(path, "other", (command) => command("system_reset"))),
    ).rejects.toThrow("identity does not match");
    expect(commands).not.toContain("system_reset");
  }));

test("a deadline closes pending QMP replies without stopping the guest", () =>
  fixture(
    async (path, commands) => {
      await expect(
        Effect.runPromise(withQmpEffect(path, (command) => command("query-status"), 50)),
      ).rejects.toThrow("guest was left running");
      expect(commands).toEqual(["qmp_capabilities", "query-status"]);
    },
    (request, reply) => {
      if (request.execute === "qmp_capabilities") reply();
    },
  ));

test("cancelling lab vm click waits for QMP to acknowledge button-up", () => {
  const controller = new AbortController();
  const release = Promise.withResolvers<() => void>();
  const events: string[] = [];
  const name = "sa-windows-0123456789ab";
  const vmDirectory = join(root, ".stackanvil", "lab", "vms", "windows");
  const controlPath = join(vmDirectory, "control.socket");
  const profilePath = join(vmDirectory, "profile.json");
  const pidPath = join(vmDirectory, "windows-11", `${name}.pid`);
  const profile = JSON.stringify({
    version: 1,
    guest: "windows",
    release: "11",
    name,
    cores: 4,
    ramGiB: 8,
    diskGiB: 128,
  });
  return fixture(
    async (path) => {
      const { existsSync } = fs;
      const { readFile } = fsPromises;
      const { createConnection } = net;
      const exists = spyOn(fs, "existsSync").mockImplementation(
        (file) => file === pidPath || existsSync(file),
      );
      const read = spyOn(fsPromises, "readFile").mockImplementation(((
        file: Parameters<typeof readFile>[0],
        options: Parameters<typeof readFile>[1],
      ) => {
        if (file === profilePath) return Promise.resolve(profile);
        if (file === pidPath) return Promise.resolve("42");
        if (file === "/proc/42/cmdline") return Promise.resolve(`qemu\0-name\0${name}\0`);
        return readFile(file, options);
      }) as typeof readFile);
      const connect = spyOn(net, "createConnection").mockImplementation((...args) =>
        args[0] === controlPath
          ? createConnection(path)
          : Reflect.apply(createConnection, net, args),
      );
      const completed = Effect.runPromiseExit(
        mainEffect(["vm", "click", "windows", "0.5", "0.5", "right", "2000"]),
        { signal: controller.signal },
      ).then((exit) => {
        events.push("root finished");
        return exit;
      });
      try {
        const acknowledgeRelease = await Promise.race([
          release.promise,
          completed.then(() => undefined),
        ]);
        expect(acknowledgeRelease).toBeFunction();
        await new Promise<void>((resolve) => setImmediate(resolve));
        expect(events).toEqual(["right down", "right up"]);
        acknowledgeRelease?.();
        const exit = await completed;
        expect(Exit.isFailure(exit) && Cause.hasInterruptsOnly(exit.cause)).toBe(true);
        expect(events).toEqual(["right down", "right up", "root finished"]);
      } finally {
        controller.abort();
        await completed;
        connect.mockRestore();
        read.mockRestore();
        exists.mockRestore();
      }
    },
    (request, reply) => {
      if (request.execute === "query-name") {
        reply({ name });
        return;
      }
      const event = request.arguments?.events?.find(({ type }) => type === "btn");
      if (event?.data.down === undefined) {
        reply();
        return;
      }
      if (event.data.down) {
        events.push(`${event.data.button} down`);
        controller.abort();
      } else {
        events.push(`${event.data.button} up`);
        release.resolve(reply);
      }
    },
  );
}, 7500);

test("cancelling a held pointer releases its button", async () => {
  const messages: Array<Record<string, unknown> | undefined> = [];
  await Effect.runPromise(
    Effect.gen(function* () {
      const fiber = yield* clickPointerEffect(
        (_execute, args) =>
          Effect.sync(() => {
            messages.push(args);
          }),
        0.5,
        0.5,
        "left",
        2000,
      ).pipe(Effect.forkChild);
      yield* TestClock.adjust(100);
      yield* Fiber.interrupt(fiber);
    }).pipe(Effect.provide(TestClock.layer())),
  );
  expect(messages).toHaveLength(3);
  expect(messages[2]).toEqual({ events: [{ type: "btn", data: { button: "left", down: false } }] });
});

test("unacknowledged press and release commands cannot block cancellation indefinitely", async () => {
  let commands = 0;
  const exit = await Effect.runPromise(
    Effect.gen(function* () {
      const fiber = yield* clickPointerEffect(
        () =>
          Effect.suspend(() => {
            commands++;
            return commands === 1 ? Effect.void : Effect.never;
          }),
        0.5,
        0.5,
        "left",
        2000,
      ).pipe(Effect.forkChild);
      yield* TestClock.adjust(100);
      expect(commands).toBe(2);
      const cancellation = yield* Fiber.interrupt(fiber).pipe(Effect.forkChild);
      yield* Effect.yieldNow;
      expect(commands).toBe(3);
      yield* TestClock.adjust(1000);
      yield* Fiber.join(cancellation);
      return yield* Fiber.await(fiber);
    }).pipe(Effect.provide(TestClock.layer())),
  );
  expect(Exit.isFailure(exit) && Cause.squash(exit.cause)).toMatchObject({
    message: "QMP pointer release timed out. The guest was left running.",
  });
});
