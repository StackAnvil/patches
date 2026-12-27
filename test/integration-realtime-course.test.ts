import { expect, test } from "bun:test";
import type { Frame } from "../src/capture/feedback.ts";
import { courseController } from "../src/integration/realtime-course.ts";

// Half-resolution samples from the 854 x 480 plain Java client.
function scene(): Frame {
  const height = 240,
    width = 427;
  const rgb = new Uint8Array(width * height * 3);
  rgb.set([246, 246, 246], (218 * width + 124) * 3);
  rgb.set([161, 178, 157], (219 * width + 124) * 3);
  rgb.set([213, 232, 208], (224 * width + 122) * 3);
  return { width, height, rgb, timeMs: 0 };
}

function fill(frame: Frame, x: number, y: number, width: number, height: number, color: number[]) {
  for (let py = y; py < y + height; py++)
    for (let px = x; px < x + width; px++) frame.rgb.set(color, (py * frame.width + px) * 3);
}

const lime = [75, 125, 12];
const red = [136, 30, 30];

test("the course ignores the tutorial stripe and steers toward wool on either side", () => {
  for (const sign of [-1, 1]) {
    const { decide } = courseController(() => true);
    const frame = scene();
    fill(frame, 270, 92, 113, 1, [14, 110, 0]);
    fill(frame, 203 + sign * 38, 112, 21, 21, lime);
    fill(frame, 110, 144, 200, 46, red);
    expect(Math.sign(decide(frame)?.look?.[0] ?? 0)).toBe(sign);
  }
});

test("jump input follows visible progress and stops attacking when the shaded backing appears", () => {
  const { decide } = courseController(() => true);
  const approach = scene();
  fill(approach, 201, 111, 25, 25, lime);
  fill(approach, 110, 167, 200, 23, red);
  expect(decide(approach)?.hold).toEqual(["w", "space"]);
  const airborne = scene();
  fill(airborne, 200, 147, 27, 27, lime);
  expect(decide(airborne)?.hold).toEqual(["w"]);
  // A short jump that lands in front of the obstacle needs another attempt.
  expect(decide(approach)?.hold).toEqual(["w", "space"]);
  const close = scene();
  fill(close, 183, 98, 60, 60, lime);
  expect(decide(close)?.hold).toEqual(["left"]);
  const finished = scene();
  fill(finished, 188, 102, 48, 48, [13, 14, 42]);
  expect(decide(finished)).toBeNull();
});

test("losing the HUD, server, or course marker stops the controller", () => {
  let alive = true;
  const { guard, decide } = courseController(() => alive);
  const frame = scene();
  guard(frame);
  expect(() => decide(frame)).toThrow("wool target");
  frame.rgb.fill(0);
  expect(() => {
    guard(frame);
  }).toThrow("hotbar");
  alive = false;
  expect(() => {
    guard(scene());
  }).toThrow("game process");
});
