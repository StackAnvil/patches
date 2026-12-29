import { describe, expect, test } from "bun:test";
import {
  chestViewport,
  containerPoint,
  javaInventoryViewport,
} from "../src/integration/container-viewport.ts";

describe("container viewport", () => {
  test.each([
    { width: 854, height: 480, scale: 1 },
    { width: 854, height: 480, scale: 2 },
    { width: 1920, height: 1080, scale: 4 },
  ])(
    "detects the menu scale and uses it for the actual slot click",
    async ({ width, height, scale }) => {
      const window = { width, height };
      const left = (window.width - 176 * scale) / 2;
      const top = (window.height - 168 * scale) / 2;
      const header = top + 15 * scale;
      const footer = top + 162 * scale;
      const viewport = await chestViewport(window, async (x, y) => {
        const px = Math.floor(x * (window.width - 1));
        const py = Math.floor(y * (window.height - 1));
        // The Java tutorial toast overlaps the upper-right corner of the chest.
        if (px > width * 0.62 && py < height * 0.25) return [222, 222, 222];
        return (Math.abs(py - header) < 0.01 || Math.abs(py - footer) < 0.01) &&
          px >= left &&
          px <= left + 176 * scale
          ? [198, 198, 198]
          : [0, 0, 0];
      });
      expect(viewport?.containerScale).toBe(scale);
      const point = containerPoint(viewport!, 176, 168, 17, 27);
      expect(Math.floor(point[0] * (window.width - 1))).toBe(left + 17 * scale);
      expect(Math.floor(point[1] * (window.height - 1))).toBe(top + 27 * scale);
    },
  );

  test("clicks the visible emerald when a sparse chest also fits the smaller scale", async () => {
    const window = { width: 854, height: 480 };
    const viewport = await chestViewport(window, async (x, y) => {
      const px = Math.floor(x * 853);
      const py = Math.floor(y * 479);
      return px >= 251 && px < 603 && py >= 72 && py < 408 ? [198, 198, 198] : [0, 0, 0];
    });
    const [x, y] = containerPoint(viewport!, 176, 168, 16, 47);
    expect([Math.floor(x * 853), Math.floor(y * 479)]).toEqual([283, 166]);
  });

  test("requires both header and footer samples before clicking", async () => {
    const window = { width: 854, height: 478 };
    expect(
      await chestViewport(window, async (_x, y) => (y < 0.5 ? [198, 198, 198] : [0, 0, 0])),
    ).toBeNull();
    expect(await chestViewport(window, async () => [])).toBeNull();
  });
});

test("distinguishes the Java survival inventory from the matching lower chest slots", async () => {
  const window = { width: 854, height: 480 };
  // Frame and slot borders from the two 854 x 480 integration captures at GUI scale 2.
  const pixels = new Map([
    ["403,196", 55],
    ["265,240", 55],
    ["265,356", 55],
    ["263,238", 198],
  ]);
  const read = async (x: number, y: number) => {
    const shade = pixels.get(`${Math.floor(x * 853)},${Math.floor(y * 479)}`);
    return shade === undefined ? [] : [shade, shade, shade];
  };
  expect(await javaInventoryViewport(window, read)).not.toBeNull();
  pixels.set("403,196", 139);
  expect(await javaInventoryViewport(window, read)).toBeNull();
});

test("targets the shifted Java inventory slots beside an open recipe book", async () => {
  const pixels = new Map([
    ["557,196", 55],
    ["419,240", 55],
    ["419,356", 55],
    ["417,238", 198],
  ]);
  const panel = await javaInventoryViewport({ width: 854, height: 480 }, async (x, y) => {
    const shade = pixels.get(`${Math.floor(x * 853)},${Math.floor(y * 479)}`);
    return shade === undefined ? [] : [shade, shade, shade];
  });
  expect(panel).not.toBeNull();
  for (const [x, y, px, py] of [
    [16, 92, 437, 258],
    [16, 150, 437, 374],
    [85, 70, 575, 214],
  ] as const) {
    const point = containerPoint(panel!, 176, 166, x, y);
    expect([Math.floor(point[0] * 853), Math.floor(point[1] * 479)]).toEqual([px, py]);
  }
});
