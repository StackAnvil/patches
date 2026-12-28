import { createConnection, type Socket } from "node:net";
import { Schema } from "effect";
import { encodeJson, parseJson } from "../guards.ts";
import type { WindowInfo } from "./ui.ts";

/** RGB24 at half the selected window's resolution. The next frame reuses the buffer. */
export interface Frame {
  width: number;
  height: number;
  rgb: Uint8Array;
  timeMs: number;
}

interface Controls {
  /** Complete set of held key names and mouse buttons (left, right or middle). */
  hold?: readonly string[];
  /** A relative motion applied once, even when several frames share a tick. */
  look?: readonly [number, number];
}

export interface FeedbackOptions {
  durationMs: number;
  fps?: number;
  signal?: AbortSignal;
  /** Check every frame, including those between decisions. Throw to release all inputs. */
  guard: (frame: Frame) => undefined;
  /** Called on the first frame of each 50 ms interval. Returning null finishes the session. */
  decide: (frame: Frame) => Controls | null;
}

const FrameHeader = Schema.Struct({
  frame: Schema.Int,
  timeUs: Schema.Int,
  latencyUs: Schema.Int,
  width: Schema.Int,
  height: Schema.Int,
});
const Message = Schema.Union([
  FrameHeader,
  Schema.Struct({ code: Schema.Int, error: Schema.NullOr(Schema.String) }),
]);

/** Frames can span several socket reads. The sender waits for our reply before sending more. */
async function* readFrames(socket: Socket, window: WindowInfo) {
  const width = Math.ceil(window.width / 2);
  const height = Math.ceil(window.height / 2);
  const rgb = Buffer.alloc(width * height * 3);
  let header = "";
  let current: typeof FrameHeader.Type | undefined;
  let used = 0;
  let sequence = 1;
  for await (const chunk of socket) {
    if (!Buffer.isBuffer(chunk)) throw new TypeError("Expected binary frame data.");
    let bytes = chunk;
    if (!current) {
      const newline = chunk.indexOf(10);
      header += chunk.toString("utf8", 0, newline === -1 ? chunk.length : newline);
      if (header.length > 16_384) throw new Error("Invalid feedback header.");
      if (newline === -1) continue;
      const message = parseJson(Message, header);
      header = "";
      if ("code" in message) {
        if (message.code !== 0) throw new Error(message.error ?? "Control session failed.");
        return;
      }
      if (message.width !== width || message.height !== height || message.frame !== sequence)
        throw new Error("Unexpected control frame or window size.");
      current = message;
      bytes = chunk.subarray(newline + 1);
    }
    if (used + bytes.length > rgb.length) throw new Error("Unexpected data after control frame.");
    used += bytes.copy(rgb, used);
    if (used < rgb.length) continue;
    yield { ...current, rgb };
    current = undefined;
    used = 0;
    sequence++;
  }
  throw new Error("Private feedback session disconnected.");
}

/** The input service waits for one decision before capturing the next frame. */
export async function runFeedback(path: string, window: WindowInfo, options: FeedbackOptions) {
  const { durationMs, fps = 60, signal } = options;
  if (!Number.isInteger(durationMs) || durationMs < 1 || durationMs > 10_000)
    throw new Error("Feedback duration must be 1 to 10000 ms.");
  if (!Number.isInteger(fps) || fps < 30 || fps > 60)
    throw new Error("Feedback frame rate must be 30 to 60 FPS.");
  signal?.throwIfAborted();
  const socket = createConnection({ path });
  const abort = () => {
    socket.destroy(new Error("Feedback aborted."));
  };
  signal?.addEventListener("abort", abort, { once: true });
  try {
    socket.setTimeout(2000, () => {
      socket.destroy(new Error("No response from the private input service."));
    });
    socket.write(`${encodeJson({ window: Number(window.id), durationMs, fps })}\n`);
    let frames = 0;
    let decisions = 0;
    let tick = -1;
    let firstUs = 0;
    let lastUs = 0;
    let maxGapUs = 0;
    let maxLatencyUs = 0;
    let state: Controls | null = {};
    for await (const message of readFrames(socket, window)) {
      const { timeUs, width, height, rgb } = message;
      if (state === null || timeUs < lastUs) throw new Error("Unexpected control frame.");
      if (frames === 0) firstUs = timeUs;
      else maxGapUs = Math.max(maxGapUs, timeUs - lastUs);
      maxLatencyUs = Math.max(maxLatencyUs, message.latencyUs);
      lastUs = timeUs;
      frames++;
      const frame = { rgb, width, height, timeMs: timeUs / 1000 };
      options.guard(frame);
      const nextTick = Math.floor((timeUs - firstUs) / 50_000);
      if (nextTick !== tick) {
        tick = nextTick;
        state = options.decide(frame);
        decisions++;
      } else {
        // Reaffirm held keys on every frame without applying relative motion twice.
        state = { hold: state.hold ?? [] };
      }
      signal?.throwIfAborted();
      socket.write(`${encodeJson(state && { ...state, frame: message.frame })}\n`);
    }
    if (state !== null) throw new Error("Control session ended before the goal was reached.");
    const elapsedMs = (lastUs - firstUs) / 1000;
    return {
      frames,
      decisions,
      elapsedMs,
      fps: elapsedMs ? ((frames - 1) * 1000) / elapsedMs : 0,
      maxGapMs: maxGapUs / 1000,
      maxLatencyMs: maxLatencyUs / 1000,
    };
  } finally {
    signal?.removeEventListener("abort", abort);
    socket.destroy();
  }
}
