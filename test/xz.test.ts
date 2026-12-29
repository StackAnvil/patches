import { expect, test } from "bun:test";
import { unxzArchive, xzArchive } from "../libs/bedrock-assets/bun/xz.ts";

const payload = Buffer.from("native resource ".repeat(64));

test("writes the same xz bytes for the same archive and reads them back", async () => {
  const bytes = await xzArchive(payload);
  expect(await xzArchive(payload)).toEqual(bytes);
  expect(await unxzArchive(bytes, payload.length)).toEqual(payload);
  await expect(unxzArchive(bytes, payload.length - 1)).rejects.toThrow("exceeds the size limit");
});

test("rejects truncated and corrupted xz archives", async () => {
  const bytes = await xzArchive(payload);
  await expect(unxzArchive(bytes.subarray(0, bytes.length - 8), payload.length)).rejects.toThrow();
  const corrupted = Buffer.from(bytes);
  corrupted[corrupted.length - 40]! ^= 1;
  await expect(unxzArchive(corrupted, payload.length)).rejects.toThrow();
});

test("rejects a dictionary larger than the Java readers allow", async () => {
  const bytes = Buffer.from(await xzArchive(payload));
  // The first block header holds the LZMA2 dictionary size code. A small archive gets the smallest
  // preset dictionary, code 22 for 8 MiB, so readers allocate less; code 30 means 128 MiB.
  expect(bytes.subarray(14, 17)).toEqual(Buffer.from([0x21, 0x01, 22]));
  bytes[16] = 30;
  await expect(unxzArchive(bytes, payload.length)).rejects.toThrow("Unsupported xz archive format");
});
