import { afterEach, describe, expect, test } from "bun:test";
import { mkdtemp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { bundleBedrockAssets } from "../libs/bedrock-assets/bun/index.ts";
import { archiveEntries } from "../src/bedrock-assets.ts";
import { decodeOpusSound, decodeSoundBank, encodeOpusSound, resample } from "../libs/bedrock-assets/bun/sound-bank.ts";

/** Builds a single-stream FSB5 bank like the Java library's BedrockSoundBankTest at 48 kHz. */
function soundBank(codec: number, channels: number, samples: number, metadata: Buffer, encoded: Buffer) {
  const bank = Buffer.alloc(68 + metadata.length + encoded.length);
  bank.writeUInt32LE(0x35_42_53_46, 0);
  bank.writeUInt32LE(1, 4);
  bank.writeUInt32LE(1, 8);
  bank.writeUInt32LE(8 + metadata.length, 12);
  bank.writeUInt32LE(encoded.length, 20);
  bank.writeUInt32LE(codec, 24);
  const mode =
    (BigInt(samples) << 34n) | (BigInt(channels - 1) << 5n) | (9n << 1n) | (metadata.length === 0 ? 0n : 1n);
  bank.writeBigUInt64LE(mode, 60);
  metadata.copy(bank, 68);
  encoded.copy(bank, 68 + metadata.length);
  return bank;
}

function fadpcmFrame(predictors: number, shifts: number, recent: number, nibbles: number) {
  const frame = Buffer.alloc(140);
  frame.writeUInt32LE(predictors >>> 0, 0);
  frame.writeUInt32LE(shifts >>> 0, 4);
  frame.writeInt16LE(recent, 8);
  for (let word = 0; word < 32; word++) frame.writeUInt32LE(nibbles >>> 0, 12 + word * 4);
  return frame;
}

function sines(rate: number, samples: number) {
  const pcm = new Int16Array(samples * 2);
  for (let frame = 0; frame < samples; frame++) {
    pcm[frame * 2] = Math.round(16_000 * Math.sin((2 * Math.PI * 441 * frame) / rate));
    pcm[frame * 2 + 1] = Math.round(8000 * Math.sin((2 * Math.PI * 882 * frame) / rate));
  }
  return pcm;
}

describe("FSB5 decoding", () => {
  // These cases and their expected samples match the Java library's BedrockSoundBankTest.
  test("preserves PCM16 samples and inclusive loop metadata", () => {
    const pcm = Buffer.alloc(12);
    for (let index = 0; index < 6; index++) pcm.writeInt16LE(index * 1000 - 2000, index * 2);
    const metadata = Buffer.alloc(12);
    metadata.writeUInt32LE((3 << 25) | (8 << 1), 0);
    metadata.writeUInt32LE(1, 4);
    metadata.writeUInt32LE(2, 8);
    const audio = decodeSoundBank(soundBank(2, 2, 3, metadata, pcm));
    expect([...audio.pcm]).toEqual([-2000, -1000, 0, 1000, 2000, 3000]);
    expect(audio).toMatchObject({ sampleRate: 48_000, channels: 2, samples: 3, loopStart: 1, loopEnd: 3 });
  });

  test("interleaves FADPCM channels and trims the last frame", () => {
    const encoded = Buffer.concat(
      [1, 14, 3, 12].map((value) => fadpcmFrame(0, 0, 0, value * 0x11_11_11_11)),
    );
    const audio = decodeSoundBank(soundBank(16, 2, 257, Buffer.alloc(0), encoded));
    expect(audio.pcm.length).toBe(257 * 2);
    for (let frame = 0; frame < 256; frame++) expect([audio.pcm[frame * 2], audio.pcm[frame * 2 + 1]]).toEqual([1, -2]);
    expect([audio.pcm[512], audio.pcm[513]]).toEqual([3, -4]);
  });

  test("applies FADPCM prediction, clipping and custom sample rates", () => {
    const metadata = Buffer.alloc(8);
    metadata.writeUInt32LE((2 << 25) | (4 << 1), 0);
    metadata.writeUInt32LE(32_000, 4);
    const predicted = decodeSoundBank(soundBank(16, 1, 256, metadata, fadpcmFrame(0x11_11_11_11, 0, 1000, 0)));
    expect(predicted.sampleRate).toBe(32_000);
    expect(predicted.pcm[0]).toBe(937);
    const clipped = decodeSoundBank(soundBank(16, 1, 8, Buffer.alloc(0), fadpcmFrame(0, -1, 0, 0x77_77_77_77)));
    expect([...clipped.pcm]).toEqual(Array.from({ length: 8 }, () => 32_767));
  });

  test("rejects truncated banks and oversized output", () => {
    const bank = soundBank(16, 1, 256, Buffer.alloc(0), Buffer.alloc(140));
    for (const length of [0, 67, 100, bank.length - 1])
      expect(() => decodeSoundBank(bank.subarray(0, length))).toThrow();
    const excessive = Buffer.from(bank);
    excessive.writeBigUInt64LE(0xff_ff_ff_fc_00_00_00_12n, 60);
    expect(() => decodeSoundBank(excessive)).toThrow("Invalid Bedrock sound dimensions");
  });
});

describe("Opus sound container", () => {
  const source = { pcm: sines(44_100, 4410), sampleRate: 44_100, channels: 2, samples: 4410, loopStart: 441, loopEnd: 3969 };

  test("writes the scaled length, loop, pre-skip and packet table at 48 kHz", () => {
    const bytes = encodeOpusSound(source);
    expect(bytes.toString("latin1", 0, 4)).toBe("SAOP");
    expect([bytes[4], bytes[5], bytes.readUInt16LE(6)]).toEqual([1, 2, 312]);
    expect([8, 12, 16, 20, 24].map((offset) => bytes.readUInt32LE(offset))).toEqual([48_000, 4800, 480, 4320, 6]);
    let payload = 0;
    for (let packet = 0; packet < 6; packet++) payload += bytes.readUInt16LE(28 + packet * 2);
    expect(28 + 6 * 2 + payload).toBe(bytes.length);
    expect(encodeOpusSound(source)).toEqual(bytes);
  });

  test.each(["current bundle", "Java decoder fixture"])("decodes the %s close to the source waveform", async (input) => {
    const bytes = input === "current bundle"
      ? encodeOpusSound(source)
      : await readFile(join(import.meta.dir, "../libs/bedrock-audio/src/test/resources/opus/sine-44k-stereo.saop"));
    const audio = decodeOpusSound(bytes);
    expect(audio).toMatchObject({ sampleRate: 48_000, channels: 2, samples: 4800, loopStart: 480, loopEnd: 4320 });
    const expected = sines(48_000, 4800);
    let signal = 0;
    let noise = 0;
    for (let index = 480 * 2; index < 4320 * 2; index++) {
      signal += expected[index]! ** 2;
      noise += (expected[index]! - audio.pcm[index]!) ** 2;
    }
    expect(audio.pcm.length).toBe(4800 * 2);
    expect(10 * Math.log10(signal / noise)).toBeGreaterThan(25);
  });

  test("moves low rates to the next Opus rate and keeps short loops", () => {
    const mono = { pcm: new Int16Array(1000).fill(1000), sampleRate: 22_050, channels: 1, samples: 1000, loopStart: 0, loopEnd: 0 };
    const bytes = encodeOpusSound(mono);
    expect([bytes.readUInt16LE(6), bytes.readUInt32LE(8), bytes.readUInt32LE(12), bytes.readUInt32LE(20)]).toEqual([156, 24_000, 1088, 0]);
    const resampled = resample(mono, 24_000);
    // A constant level survives the filter away from the edges.
    expect(resampled.pcm.slice(100, 900).every((sample) => sample === 1000)).toBe(true);
    // Frames 11 and 12 both round to 6 at half the rate, so the loop start moves back one frame.
    const downsampled = resample({ ...mono, sampleRate: 96_000, loopStart: 11, loopEnd: 12 }, 48_000);
    expect([downsampled.samples, downsampled.loopStart, downsampled.loopEnd]).toEqual([500, 5, 6]);
  });
});

const games: string[] = [];
afterEach(async () => {
  await Promise.all(games.splice(0).map((directory) => rm(directory, { recursive: true, force: true })));
});

test("bundles sound banks as identical Opus archives on every run", async () => {
  const game = await mkdtemp(join(tmpdir(), "stackanvil-sound-bundle-"));
  games.push(game);
  const root = join(game, "data", "resource_packs", "vanilla_1.26.51");
  await mkdir(join(root, "sounds", "mob"), { recursive: true });
  await writeFile(join(root, "manifest.json"), JSON.stringify({ header: { version: [1, 26, 51] } }));
  const pcm = Buffer.from(sines(48_000, 2000).buffer);
  await writeFile(join(root, "sounds", "mob", "step.fsb"), soundBank(2, 2, 2000, Buffer.alloc(0), pcm));
  const outputs = [join(game, "first"), join(game, "second")];
  for (const output of outputs) await bundleBedrockAssets(game, "1.26.51.1", output);
  const [first, second] = await Promise.all(outputs.map((output) => readFile(join(output, "builtin-01.zip.xz"))));
  expect(second).toEqual(first!);
  const sound = (await archiveEntries(first!)).get("library/vanilla_1.26.51/sounds/mob/step.fsb")!();
  expect(decodeOpusSound(sound)).toMatchObject({ sampleRate: 48_000, channels: 2, samples: 2000 });
});
