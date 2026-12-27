import { Number as Num } from "effect";
import type { FeedbackOptions, Frame } from "../capture/feedback.ts";
import { hotbarSelection } from "./graphics.ts";

function observe({ width, height, rgb }: Frame) {
  let left = width;
  let right = 0;
  const green = new Uint16Array(width);
  let blue = 0;
  let aligned = false;
  let barrier = height;
  const center = Math.floor(width / 2);
  const radius = Math.min(center, Math.floor(height * 0.4));
  for (let y = Math.floor(height * 0.35); y < height * 0.91; y++) {
    let red = 0;
    for (let x = center - radius; x < center + radius; x++) {
      const offset = (y * width + x) * 3;
      const r = rgb[offset] ?? 0;
      const g = rgb[offset + 1] ?? 0;
      const b = rgb[offset + 2] ?? 0;
      if (g > 48 && g > r * 1.28 && g > b * 1.7) {
        green[x] = (green[x] ?? 0) + 1;
        if (Math.abs(x - center) < height * 0.035 && Math.abs(y - height / 2) < height * 0.01)
          aligned = true;
      }
      if (Math.abs(x - center) < height * 0.08) {
        // The blue concrete sits one block back, in shadow.
        if (b > 24 && b > g * 1.8 && b > r * 1.8 && Math.abs(y - height / 2) < height * 0.08)
          blue++;
        if (y > height / 2 && r > 50 && r > g * 2 && r > b * 2) red++;
      }
    }
    if (red > height * 0.1) barrier = Math.min(barrier, y);
  }
  // Ignore the thin green progress strip in Java's movement tutorial.
  for (const [x, count] of green.entries()) {
    if (count < height * 0.03) continue;
    left = Math.min(left, x);
    right = Math.max(right, x);
  }
  return {
    aligned,
    target: right - left > height * 0.04,
    cleared: blue > height * height * 0.005,
    offset: ((left + right) / 2 - center) / height,
    size: (right + 1 - left) / height,
    barrier: barrier / height,
  };
}

/** This driver knows only the course's colors and the plain client's HUD. */
export function courseController(alive: () => boolean): FeedbackOptions {
  let phase: "approach" | "jump" | "advance" | "break" = "approach";
  return {
    durationMs: 6500,
    guard({ width, height, rgb }) {
      if (!alive()) throw new Error("A game process stopped during the course.");
      for (const sample of hotbarSelection(width, height, 0)) {
        const offset = (sample.y * width + sample.x) * 3;
        if (!sample.rgb.every((channel, i) => Math.abs((rgb[offset + i] ?? -1) - channel) <= 2))
          throw new Error("Lost the selected hotbar slot. Stopping feedback control.");
      }
    },
    decide(frame) {
      const { target, cleared, offset, size, barrier, aligned } = observe(frame);
      if (phase === "break" && cleared) return null;
      if (!target) throw new Error("Lost the wool target before seeing the blue block.");
      // Aim in units of viewport height so the turn is independent of aspect ratio.
      const turn = Num.clamp(Math.round(offset * 110), { minimum: -20, maximum: 20 });
      const look = [turn, 0] as const;
      if (Math.abs(offset) >= 0.035) return { look };
      // The top edge of the barrier moves down the screen as the player approaches.
      if (phase === "approach") {
        if (barrier === 1) throw new Error("Lost the red barrier before the jump.");
        if (barrier > 0.67) phase = "jump";
      }
      // The wool spans 14% of the view height once we are over the barrier.
      // Release Jump as the wool drops below the crosshair. Only retry if
      // the player lands in front of the barrier and can see the wool again.
      if (phase === "jump") {
        if (size < 0.14) return { hold: aligned ? ["w", "space"] : ["w"], look };
        phase = "advance";
      }
      if (phase === "advance" && size >= 0.23) {
        if (!aligned) return {};
        phase = "break";
      }
      if (phase === "break") return { hold: ["left"], look };
      return { hold: ["w"], look };
    },
  };
}
