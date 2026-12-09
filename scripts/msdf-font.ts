import { deflateSync, inflateSync } from "node:zlib";

/** Glyph cells per atlas row and column, and the native 1.26.60 MSDF cell size. */
const GRID = 16;
const SOURCE_CELL = 64;
/** Coverage pages halve the native cell, which keeps the bundled pages small. */
const COVERAGE_CELL = 32;
const SAMPLES = 4;
/**
 * Native 1.26.60.5 draws the smooth face heavier than the MSDF midpoint. A fit of a paired title capture of
 * "HHHHHHHH" places the glyph edge at a median distance of 74/255 (mean error 3.6 levels across the glyph).
 */
const NATIVE_EDGE = 74;
const SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

interface Image {
  width: number;
  height: number;
  channels: number;
  pixels: Uint8Array;
}

/** Decodes the 8-bit, non-interlaced RGB or RGBA PNGs that the native font archive uses. */
export function decodePng(bytes: Uint8Array): Image {
  const data = Buffer.from(bytes);
  if (!data.subarray(0, 8).equals(SIGNATURE)) throw new Error("Not a PNG image");
  let offset = 8;
  let width = 0;
  let height = 0;
  let channels = 0;
  const compressed: Buffer[] = [];
  while (offset + 8 <= data.length) {
    const length = data.readUInt32BE(offset);
    const type = data.toString("ascii", offset + 4, offset + 8);
    const body = data.subarray(offset + 8, offset + 8 + length);
    if (body.length !== length) throw new Error("Truncated PNG chunk");
    if (type === "IHDR") {
      width = body.readUInt32BE(0);
      height = body.readUInt32BE(4);
      const depth = body[8];
      const color = body[9];
      const interlace = body[12];
      channels = color === 6 ? 4 : color === 2 ? 3 : 0;
      if (depth !== 8 || channels === 0 || interlace !== 0)
        throw new Error("Unsupported PNG layout");
    } else if (type === "IDAT") compressed.push(body);
    else if (type === "IEND") break;
    offset += 12 + length;
  }
  if (width === 0 || height === 0 || width > 4096 || height > 4096)
    throw new Error("Invalid PNG size");
  const raw = inflateSync(Buffer.concat(compressed));
  const stride = width * channels;
  if (raw.length !== height * (stride + 1)) throw new Error("Invalid PNG data length");
  const pixels = new Uint8Array(height * stride);
  for (let y = 0; y < height; y++) {
    const filter = raw[y * (stride + 1)];
    const row = raw.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1));
    for (let x = 0; x < stride; x++) {
      const left = x >= channels ? (pixels[y * stride + x - channels] ?? 0) : 0;
      const up = y > 0 ? (pixels[(y - 1) * stride + x] ?? 0) : 0;
      const corner = x >= channels && y > 0 ? (pixels[(y - 1) * stride + x - channels] ?? 0) : 0;
      let predicted: number;
      if (filter === 0) predicted = 0;
      else if (filter === 1) predicted = left;
      else if (filter === 2) predicted = up;
      else if (filter === 3) predicted = (left + up) >> 1;
      else if (filter === 4) {
        const estimate = left + up - corner;
        const toLeft = Math.abs(estimate - left);
        const toUp = Math.abs(estimate - up);
        const toCorner = Math.abs(estimate - corner);
        predicted = toLeft <= toUp && toLeft <= toCorner ? left : toUp <= toCorner ? up : corner;
      } else throw new Error("Invalid PNG filter");
      pixels[y * stride + x] = ((row[x] ?? 0) + predicted) & 0xff;
    }
  }
  return { width, height, channels, pixels };
}

function chunk(type: string, body: Uint8Array): Buffer {
  const header = Buffer.alloc(8);
  header.writeUInt32BE(body.length);
  header.write(type, 4, "ascii");
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(Buffer.concat([header.subarray(4), body])));
  return Buffer.concat([header, body, crc]);
}

function crc32(bytes: Uint8Array): number {
  let crc = 0xff_ff_ff_ff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit++) crc = crc & 1 ? (crc >>> 1) ^ 0xed_b8_83_20 : crc >>> 1;
  }
  return (crc ^ 0xff_ff_ff_ff) >>> 0;
}

/** Encodes an 8-bit RGBA image without interlacing. */
export function encodePng(width: number, height: number, rgba: Uint8Array): Buffer {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width);
  header.writeUInt32BE(height, 4);
  header.set([8, 6, 0, 0, 0], 8);
  const raw = Buffer.alloc(height * (width * 4 + 1));
  for (let y = 0; y < height; y++)
    raw.set(rgba.subarray(y * width * 4, (y + 1) * width * 4), y * (width * 4 + 1) + 1);
  return Buffer.concat([
    SIGNATURE,
    chunk("IHDR", header),
    chunk("IDAT", deflateSync(raw, { level: 9 })),
    chunk("IEND", new Uint8Array()),
  ]);
}

// Effect's Number.clamp allocates per call and makes this per-sample loop about 15 times slower.
/* oxlint-disable effecttsgo/prefer-effect-number -- hot loop, see above */
function bilinear(image: Image, u: number, v: number, channel: number): number {
  const x0 = Math.min(Math.max(Math.floor(u), 0), image.width - 1);
  const y0 = Math.min(Math.max(Math.floor(v), 0), image.height - 1);
  const x1 = Math.min(x0 + 1, image.width - 1);
  const y1 = Math.min(y0 + 1, image.height - 1);
  const fx = Math.min(Math.max(u - x0, 0), 1);
  const fy = Math.min(Math.max(v - y0, 0), 1);
  const at = (x: number, y: number) =>
    image.pixels[(y * image.width + x) * image.channels + channel] ?? 0;
  const top = at(x0, y0) * (1 - fx) + at(x1, y0) * fx;
  const bottom = at(x0, y1) * (1 - fx) + at(x1, y1) * fx;
  return top * (1 - fy) + bottom * fy;
}
/* oxlint-enable effecttsgo/prefer-effect-number */

/**
 * Converts a native 16x16 MSDF glyph page into a white coverage page with half-size cells. A sample is
 * inside a glyph where the median of its three bilinear distance channels reaches the native edge; each
 * output pixel averages a 4x4 grid of such samples.
 */
export function rasterizeMsdfPage(png: Uint8Array): Buffer {
  const source = decodePng(png);
  if (source.width !== GRID * SOURCE_CELL || source.height !== GRID * SOURCE_CELL)
    throw new Error("Unexpected MSDF page size");
  const size = GRID * COVERAGE_CELL;
  const scale = source.width / size;
  const output = new Uint8Array(size * size * 4);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      let inside = 0;
      for (let sy = 0; sy < SAMPLES; sy++) {
        for (let sx = 0; sx < SAMPLES; sx++) {
          const u = (x + (sx + 0.5) / SAMPLES) * scale - 0.5;
          const v = (y + (sy + 0.5) / SAMPLES) * scale - 0.5;
          const r = bilinear(source, u, v, 0);
          const g = bilinear(source, u, v, 1);
          const b = bilinear(source, u, v, 2);
          // oxlint-disable-next-line effecttsgo/prefer-effect-number -- per-sample median; Number.clamp makes this loop about 15 times slower.
          if (Math.max(Math.min(r, g), Math.min(Math.max(r, g), b)) >= NATIVE_EDGE) inside++;
        }
      }
      const target = (y * size + x) * 4;
      output.set([255, 255, 255, Math.round((inside * 255) / (SAMPLES * SAMPLES))], target);
    }
  }
  return encodePng(size, size, output);
}
