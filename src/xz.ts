import { XzCompressor, xz } from "@napi-rs/lzma";

/** The Java readers decode with this memory limit, so a larger dictionary would fail at runtime. */
const dictionaryLimit = 64 * 1024 * 1024;

/**
 * Wraps a whole archive in one xz stream. Presets 6 to 9 differ only in their LZMA2 dictionary, 8 to
 * 64 MiB, so the smallest one that spans the archive compresses as well as preset 9 while the reader
 * allocates less. The encoder is pinned pure Rust code, so equal input gives equal bytes on every
 * platform.
 */
export async function xzArchive(bytes: Uint8Array): Promise<Buffer> {
  let preset = 6;
  while (preset < 9 && bytes.length > 2 ** (preset + 17)) preset += 1;
  const encoder = new XzCompressor({ preset });
  // `update` returns a view of the encoder's buffer, so copy it before the next call.
  const head = Buffer.from(encoder.update(bytes));
  return Buffer.concat([head, await encoder.finish()]);
}

/** Returns the offset after a multibyte integer, or past the buffer when it is invalid. */
function varintEnd(data: Buffer, start: number): number {
  for (let index = start; index < start + 9; index++)
    if (((data[index] ?? 0) & 0x80) === 0) return index + 1;
  return data.length + 1;
}

/**
 * Decodes a bundled archive and rejects truncated or damaged streams through the xz check. The
 * first block must use LZMA2 alone with a dictionary that the Java readers accept.
 */
export async function unxzArchive(bytes: Uint8Array, limit: number): Promise<Buffer> {
  const data = Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const headerSize = (data[12] ?? 0) * 4 + 4;
  const flags = data[13] ?? 0xff;
  // Optional compressed and uncompressed sizes precede the filter flags.
  let offset = 14;
  for (const present of [0x40, 0x80]) if (flags & present) offset = varintEnd(data, offset);
  const properties = data[offset + 2] ?? 0xff;
  if (
    data.length < 32 ||
    !data.subarray(0, 6).equals(Buffer.from([0xfd, 0x37, 0x7a, 0x58, 0x5a, 0x00])) ||
    data[6] !== 0 ||
    ![0x01, 0x04, 0x0a].includes(data[7] ?? 0) ||
    headerSize === 4 ||
    (flags & 0x3f) !== 0 ||
    data[offset] !== 0x21 ||
    data[offset + 1] !== 1 ||
    offset + 3 > 12 + headerSize ||
    properties > 40 ||
    (2 | (properties & 1)) * 2 ** (Math.floor(properties / 2) + 11) > dictionaryLimit
  )
    throw new Error("Unsupported xz archive format");
  const result = await xz.decompress(data);
  if (result.length > limit) throw new Error("xz archive exceeds the size limit");
  return result;
}
