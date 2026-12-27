import { expect, test } from "bun:test";
import { mkdtemp, rm } from "node:fs/promises";
import { createServer, type Socket } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { expectRejection } from "./helpers/expect-rejection.ts";
import { runFeedback } from "../src/capture/feedback.ts";

const window = { id: "14", x: 0, y: 0, title: "Minecraft", width: 3, height: 2 };

async function service(
  send: (socket: Socket, request: unknown) => void | Promise<void>,
  testCase: (path: string) => Promise<void>,
) {
  const dir = await mkdtemp(join(tmpdir(), "sa-feedback-"));
  const path = join(dir, "in.sock");
  const connection = Promise.withResolvers<Socket>();
  const server = createServer(connection.resolve);
  const respond = async () => {
    const socket = await connection.promise;
    let pending = "";
    for await (const chunk of socket) {
      if (!Buffer.isBuffer(chunk)) throw new TypeError("Expected socket bytes");
      pending += chunk.toString();
      if (pending.endsWith("\n")) {
        await send(socket, JSON.parse(pending));
        pending = "";
      }
    }
  };
  await new Promise<void>((resolve, reject) => {
    server.once("error", reject);
    server.listen(path, resolve);
  });
  try {
    await Promise.all([testCase(path), respond()]);
  } finally {
    await new Promise<void>((resolve) => {
      server.close(() => {
        resolve();
      });
    });
    await rm(dir, { recursive: true, force: true });
  }
}

function frameHeader(frame: number, timeMs: number) {
  return `${JSON.stringify({
    frame,
    timeUs: timeMs * 1000,
    latencyUs: frame === 1 ? 0 : 1550,
    width: 2,
    height: 1,
  })}\n`;
}

test("fragmented frames drive one relative motion per tick and keep held keys between ticks", async () => {
  const requests: unknown[] = [];
  const guards: number[] = [];
  const ticks: number[] = [];
  const times = [8, 24, 41, 58, 61, 170];
  await service(
    async (socket, request) => {
      requests.push(request);
      if (request === null) {
        socket.end('{"code":0,"error":null}\n');
        return;
      }
      const frame = requests.length;
      const time = times[frame - 1];
      if (time === undefined) throw new Error("Too many frames requested");
      const header = frameHeader(frame, time);
      socket.write(header.slice(0, 7));
      await Bun.sleep(1);
      socket.write(header.slice(7));
      socket.write(Buffer.from([frame, 0, 10]));
      await Bun.sleep(1);
      socket.write(Buffer.from([10, 0, frame]));
    },
    async (path) => {
      const stats = await runFeedback(path, window, {
        durationMs: 2000,
        guard({ timeMs, rgb }) {
          guards.push(timeMs);
          expect([...rgb]).toEqual([guards.length, 0, 10, 10, 0, guards.length]);
        },
        decide({ timeMs }) {
          ticks.push(timeMs);
          return timeMs >= 170 ? null : { hold: ["w"], look: [7, -4] };
        },
      });
      expect(stats.frames).toBe(6);
      expect(stats.decisions).toBe(3);
      expect(stats.maxGapMs).toBe(109);
      expect(stats.maxLatencyMs).toBe(1.55);
    },
  );
  expect(guards).toEqual(times);
  expect(ticks).toEqual([8, 58, 170]);
  expect(requests).toEqual([
    { window: 14, durationMs: 2000, fps: 60 },
    { frame: 1, hold: ["w"], look: [7, -4] },
    { frame: 2, hold: ["w"] },
    { frame: 3, hold: ["w"] },
    { frame: 4, hold: ["w"], look: [7, -4] },
    { frame: 5, hold: ["w"] },
    null,
  ]);
});

test("losing the HUD between ticks closes the socket without repeating held input", async () => {
  let requests = 0;
  let decisions = 0;
  await service(
    (socket) => {
      requests++;
      socket.write(frameHeader(requests, (requests - 1) * 17));
      socket.write(Buffer.alloc(6, requests === 1 ? 255 : 0));
    },
    async (path) => {
      await expectRejection(
        runFeedback(path, window, {
          durationMs: 2000,
          guard({ rgb }) {
            if (!rgb[0]) throw new Error("Missing HUD");
          },
          decide() {
            decisions++;
            return { hold: ["w", "left"] };
          },
        }),
        "Missing HUD",
      );
    },
  );
  expect(requests).toBe(2);
  expect(decisions).toBe(1);
});

test("takeover during a decision cancels the unsent input and closes the session", async () => {
  const controller = new AbortController();
  let requests = 0;
  await service(
    (socket) => {
      requests++;
      socket.write(frameHeader(requests, 60));
      socket.write(Buffer.alloc(6));
    },
    async (path) => {
      await expectRejection(
        runFeedback(path, window, {
          durationMs: 2000,
          signal: controller.signal,
          guard() {},
          decide() {
            controller.abort(new Error("Keyboard takeover"));
            return { hold: ["w"] };
          },
        }),
        "Keyboard takeover",
      );
    },
  );
  expect(requests).toBe(1);
});

test("a stale frame cannot drive a second decision", async () => {
  let decisions = 0;
  await service(
    (socket) => {
      socket.write(frameHeader(1, decisions * 100));
      socket.write(Buffer.alloc(6));
    },
    async (path) => {
      await expectRejection(
        runFeedback(path, window, {
          durationMs: 2000,
          guard() {},
          decide() {
            decisions++;
            return { hold: ["w"] };
          },
        }),
        "Unexpected control frame",
      );
    },
  );
  expect(decisions).toBe(1);
});

test("returning null waits for the service to confirm that it released input", async () => {
  await service(
    (socket, request) => {
      if (request === null) {
        socket.end('{"code":1,"error":"Release failed"}\n');
      } else {
        socket.write(frameHeader(1, 0));
        socket.write(Buffer.alloc(6));
      }
    },
    async (path) => {
      await expectRejection(
        runFeedback(path, window, {
          durationMs: 2000,
          guard() {},
          decide: () => null,
        }),
        "Release failed",
      );
    },
  );
});
