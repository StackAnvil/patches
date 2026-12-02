import { expect, test } from "bun:test";
import { decodePng, encodePng, rasterizeMsdfPage } from "../scripts/msdf-font.ts";

/** A native-sized 1024x1024 MSDF page whose glyph cell 0x41 holds one median distance value. */
function page(value: number): Buffer {
  const size = 1024;
  const pixels = new Uint8Array(size * size * 4);
  for (let y = 4 * 64; y < 5 * 64; y++)
    for (let x = 64; x < 128; x++) pixels.set([value, value, value, 255], (y * size + x) * 4);
  return encodePng(size, size, pixels);
}

function coverage(png: Buffer, x: number, y: number): number {
  const image = decodePng(png);
  return image.pixels[(y * image.width + x) * image.channels + 3]!;
}

test("smooth pages place the glyph edge at the native 74/255 median distance", () => {
  // Paired 1.26.60.5 title captures draw the smooth face heavier than the MSDF midpoint of 128.
  const inside = rasterizeMsdfPage(page(80));
  const outside = rasterizeMsdfPage(page(70));
  // Cell 0x41 moves from 64-pixel source cells to 32-pixel coverage cells.
  expect(coverage(inside, 48, 144)).toBe(255);
  expect(coverage(outside, 48, 144)).toBe(0);
  expect(coverage(inside, 8, 8)).toBe(0);
  expect(decodePng(inside).width).toBe(512);
});

test("smooth pages reject atlases that are not native 16x16 grids of 64-pixel cells", () => {
  expect(() => rasterizeMsdfPage(encodePng(512, 512, new Uint8Array(512 * 512 * 4)))).toThrow(
    "Unexpected MSDF page size",
  );
});
