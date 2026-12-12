import { Number as Num } from "effect";
import createOpusScript, {
  type OpusScriptHandler,
  type OpusScriptModule,
} from "opusscript/build/opusscript_native_wasm.js";

/**
 * Decoded 16-bit PCM in the shape the add-on's `BedrockSoundBank.Audio` record uses. `pcm` is
 * interleaved by channel. A zero `loopEnd` means the sound does not loop.
 */
export interface SoundPcm {
  pcm: Int16Array;
  sampleRate: number;
  channels: number;
  samples: number;
  loopStart: number;
  loopEnd: number;
}

const fsb5Magic = 0x35_42_53_46;
const maxPcmBytes = 64 * 1024 * 1024;
const fsbRates = [
  4000, 8000, 11_000, 11_025, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 96_000,
];
const fadpcmCoefficients = [
  [0, 0],
  [60, 0],
  [122, 60],
  [115, 52],
  [98, 55],
  [0, 0],
  [0, 0],
] as const;
const fadpcmFrameBytes = 140;
const sampleRange = { minimum: -32_768, maximum: 32_767 };
const fadpcmFrameSamples = 256;

/**
 * Decodes a single-stream FSB5 bank with PCM16 or FADPCM samples. This is a direct port of the
 * add-on's `BedrockSoundBank` reader, which derives from vgmstream under the ISC license. It keeps
 * the same header checks so that a bank the add-on rejects also fails the bundle.
 */
export function decodeSoundBank(bytes: Uint8Array): SoundPcm {
  const data = Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (data.length < 68) throw new Error("Missing Bedrock sound bank");
  if (data.readUInt32LE(0) !== fsb5Magic || data.readInt32LE(4) !== 1 || data.readInt32LE(8) !== 1)
    throw new Error("Unsupported Bedrock sound bank header");
  const headerSize = data.readUInt32LE(12);
  const nameSize = data.readUInt32LE(16);
  const dataSize = data.readUInt32LE(20);
  const start = 60 + headerSize + nameSize;
  if (headerSize < 8 || start + dataSize !== data.length || data.readInt32LE(32) !== 0)
    throw new Error("Invalid Bedrock sound bank layout or flags");
  const codec = data.readInt32LE(24);
  if (codec !== 2 && codec !== 16)
    throw new Error(`Unsupported Bedrock sound bank codec: ${codec}`);
  const mode = data.readBigUInt64LE(60);
  const offset = Number(((mode >> 7n) & 0x7_ff_ff_ffn) << 5n);
  const samples = Number(mode >> 34n);
  const layout = Number((mode >> 5n) & 3n);
  if (layout > 1) throw new Error("Unsupported Bedrock sound channel count");
  let channels = layout + 1;
  let rate = fsbRates[Number((mode >> 1n) & 15n)];
  if (rate === undefined) throw new Error("Invalid Bedrock sound sample rate");
  let loopStart = 0;
  let loopEnd = 0;
  let cursor = 68;
  let continuation = (mode & 1n) !== 0n;
  while (continuation) {
    if (cursor + 4 > 60 + headerSize) throw new Error("Truncated Bedrock sound metadata");
    const chunk = data.readUInt32LE(cursor);
    const size = (chunk >>> 1) & 0xff_ff_ff;
    const kind = chunk >>> 25;
    cursor += 4;
    if (cursor + size > 60 + headerSize) throw new Error("Invalid Bedrock sound metadata length");
    if (kind === 1) {
      if (size !== 1) throw new Error("Invalid sound channel metadata");
      channels = data.readUInt8(cursor);
    } else if (kind === 2) {
      if (size !== 4) throw new Error("Invalid sound sample rate metadata");
      rate = data.readInt32LE(cursor);
    } else if (kind === 3) {
      if (size !== 8) throw new Error("Invalid sound loop metadata");
      loopStart = data.readInt32LE(cursor);
      const end = data.readUInt32LE(cursor + 4) + 1;
      if (loopStart < 0 || end > samples || loopStart >= end)
        throw new Error("Invalid Bedrock sound loop range");
      loopEnd = end;
    }
    cursor += size;
    continuation = (chunk & 1) !== 0;
  }
  const pcmSize = samples * channels * 2;
  if (
    samples <= 0 ||
    channels < 1 ||
    channels > 2 ||
    rate < 1000 ||
    rate > 192_000 ||
    pcmSize > maxPcmBytes ||
    offset > dataSize
  )
    throw new Error("Invalid Bedrock sound dimensions");
  let source = start + offset;
  const pcm = new Int16Array(samples * channels);
  if (codec === 2) {
    if (pcmSize > dataSize - offset) throw new Error("Truncated Bedrock PCM sound");
    for (let index = 0; index < pcm.length; index++)
      pcm[index] = data.readInt16LE(source + index * 2);
  } else {
    const blocks = Math.ceil(samples / fadpcmFrameSamples);
    if (blocks * channels * fadpcmFrameBytes > dataSize - offset)
      throw new Error("Truncated Bedrock FADPCM sound");
    for (let first = 0; first < samples; first += fadpcmFrameSamples) {
      for (let channel = 0; channel < channels; channel++) {
        fadpcmFrame(data, source, pcm, first, samples, channel, channels);
        source += fadpcmFrameBytes;
      }
    }
  }
  return { pcm, sampleRate: rate, channels, samples, loopStart, loopEnd };
}

function fadpcmFrame(
  data: Buffer,
  offset: number,
  output: Int16Array,
  first: number,
  samples: number,
  channel: number,
  channels: number,
) {
  const predictors = data.readUInt32LE(offset);
  const shifts = data.readUInt32LE(offset + 4);
  let recent = data.readInt16LE(offset + 8);
  let older = data.readInt16LE(offset + 10);
  for (let set = 0; set < 8; set++) {
    const [current, previous] = fadpcmCoefficients[((predictors >>> (set * 4)) & 15) % 7] ?? [0, 0];
    const shift = 22 - ((shifts >>> (set * 4)) & 15);
    for (let word = 0; word < 4; word++) {
      const nibbles = data.readUInt32LE(offset + 12 + set * 16 + word * 4);
      for (let nibble = 0; nibble < 8; nibble++) {
        const delta = (((nibbles >>> (nibble * 4)) & 15) << 28) >> shift;
        const sample = Num.clamp((delta - older * previous + recent * current) >> 6, sampleRange);
        const index = first + set * 32 + word * 8 + nibble;
        if (index < samples) output[index * channels + channel] = sample;
        older = recent;
        recent = sample;
      }
    }
  }
}

const opusRates = [8000, 12_000, 16_000, 24_000, 48_000] as const;

/**
 * Opus decodes only at these rates. Each bank moves to the lowest one that is not below its own
 * rate, so low-rate banks keep their smaller decoded size, and higher rates go to 48 kHz.
 */
function opusRate(rate: number): number {
  return opusRates.find((candidate) => candidate >= rate) ?? 48_000;
}

const gcd = (a: number, b: number): number => (b === 0 ? a : gcd(b, a % b));

/** Moves a sample position to the new rate, rounded to the nearest sample. */
function scalePosition(position: number, from: number, to: number): number {
  const divisor = gcd(from, to);
  const up = to / divisor;
  const down = from / divisor;
  // Doubles hold these integer products exactly: positions stay below 2^31 and rates below 2^18.
  return Math.floor((position * up * 2 + down) / (down * 2));
}

/** sin(pi * x) from basic arithmetic only, so every JavaScript engine computes the same bits. */
function sinPi(x: number): number {
  let reduced = x - 2 * Math.round(x / 2);
  if (reduced > 0.5) reduced = 1 - reduced;
  else if (reduced < -0.5) reduced = -1 - reduced;
  const angle = Math.PI * reduced;
  const square = angle * angle;
  let term = angle;
  let sum = angle;
  for (let power = 1; power <= 12; power++) {
    term *= -square / (2 * power * (2 * power + 1));
    sum += term;
  }
  return sum;
}

/** Zeroth-order modified Bessel function for the Kaiser window, from its power series. */
function besselI0(x: number): number {
  const half = x / 2;
  let term = 1;
  let sum = 1;
  for (let order = 1; order < 64; order++) {
    term *= (half / order) ** 2;
    sum += term;
  }
  return sum;
}

const kaiserBeta = 9;
const zeroCrossings = 16;
const filterPhases = 1024;
const filters = new Map<number, { taps: number; table: Float64Array }>();

/**
 * Tabulates a Kaiser-windowed sinc low-pass filter at `filterPhases + 1` fractional offsets. Each
 * row sums to one, so silence and DC levels survive. `cutoff` is in cycles per source sample.
 */
function lowPass(cutoff: number) {
  const cached = filters.get(cutoff);
  if (cached) return cached;
  const halfWidth = zeroCrossings / (2 * cutoff);
  const taps = Math.ceil(halfWidth);
  const width = 2 * taps;
  const table = new Float64Array((filterPhases + 1) * width);
  const windowScale = besselI0(kaiserBeta);
  for (let phase = 0; phase <= filterPhases; phase++) {
    let sum = 0;
    for (let tap = 0; tap < width; tap++) {
      // Tap `tap` reads source frame `base + tap - taps + 1` for an output at `base + phase / filterPhases`.
      const distance = phase / filterPhases - (tap - taps + 1);
      const ratio = distance / halfWidth;
      if (ratio * ratio >= 1) continue;
      const argument = 2 * cutoff * distance;
      const sinc = argument === 0 ? 1 : sinPi(argument) / (Math.PI * argument);
      const weight = (sinc * besselI0(kaiserBeta * Math.sqrt(1 - ratio * ratio))) / windowScale;
      table[phase * width + tap] = weight;
      sum += weight;
    }
    for (let tap = 0; tap < width; tap++)
      table[phase * width + tap] = (table[phase * width + tap] ?? 0) / sum;
  }
  const filter = { taps, table };
  filters.set(cutoff, filter);
  return filter;
}

/**
 * Resamples interleaved PCM with a windowed sinc filter whose cutoff sits at 95% of the lower
 * Nyquist frequency. Output positions are exact rational source positions; the filter weights
 * interpolate linearly between 1,024 tabulated phases, because many Bedrock banks use rates such
 * as 37,453 Hz that share no useful factor with the Opus rate. The output keeps
 * `scalePosition(samples)` frames, which preserves the duration within one sample.
 */
export function resample(audio: SoundPcm, rate: number): SoundPcm {
  if (audio.sampleRate === rate) return audio;
  const divisor = gcd(audio.sampleRate, rate);
  const up = rate / divisor;
  const down = audio.sampleRate / divisor;
  const { taps, table } = lowPass(0.475 * Math.min(1, up / down));
  const width = 2 * taps;
  const { channels, samples, pcm } = audio;
  const length = scalePosition(samples, audio.sampleRate, rate);
  const output = new Int16Array(length * channels);
  const weights = new Float64Array(width);
  for (let frame = 0; frame < length; frame++) {
    const position = frame * down;
    const base = Math.floor(position / up);
    const offset = ((position - base * up) * filterPhases) / up;
    const phase = Math.floor(offset);
    const fraction = offset - phase;
    for (let tap = 0; tap < width; tap++)
      weights[tap] =
        (table[phase * width + tap] ?? 0) * (1 - fraction) +
        (table[(phase + 1) * width + tap] ?? 0) * fraction;
    const first = base - taps + 1;
    for (let channel = 0; channel < channels; channel++) {
      let sum = 0;
      for (let tap = 0; tap < width; tap++) {
        const source = first + tap;
        if (source >= 0 && source < samples)
          sum += (weights[tap] ?? 0) * (pcm[source * channels + channel] ?? 0);
      }
      output[frame * channels + channel] = Num.clamp(Math.round(sum), sampleRange);
    }
  }
  const loopStart = scalePosition(audio.loopStart, audio.sampleRate, rate);
  const loopEnd = scalePosition(audio.loopEnd, audio.sampleRate, rate);
  return {
    pcm: output,
    sampleRate: rate,
    channels,
    samples: length,
    // Keep a loop at least one frame long after a downsample.
    loopStart: audio.loopEnd !== 0 && loopStart >= loopEnd ? Math.max(0, loopEnd - 1) : loopStart,
    loopEnd,
  };
}

/**
 * libopus 1.4 from the pinned opusscript package's WebAssembly build. It is one scalar build with
 * compiler intrinsics disabled, and WebAssembly arithmetic is fully specified, so the encoder
 * writes the same packets on every host. Native bindings and ffmpeg vary with the CPU, the
 * library build and the tool version. The package's JavaScript wrapper misplaces its PCM buffers
 * in the WebAssembly heap, so this module calls the Emscripten handler with its own buffers.
 */
let opusModule: OpusScriptModule | undefined;

const opusApplicationAudio = 2049;
const opusSetBitrate = 4002;
const opusGetLookahead = 4027;
const opusMaxPacket = 1276 * 3;
/** Each Opus packet holds 20 ms, the longest frame that still uses every codec mode. */
const opusFrameMilliseconds = 20;
const opusBitrate = 96_000;
const opusSoundMagic = "SAOP";
const opusHeaderBytes = 28;

/**
 * One Opus session with buffers in the WebAssembly heap. The opusscript handler reads 16-bit
 * samples that it first unpacks from one byte per 16-bit slot, and writes decoded samples the
 * same way, so each buffer holds twice the samples' byte size.
 */
class OpusSession {
  readonly #module: OpusScriptModule;
  readonly #handler: OpusScriptHandler;
  readonly #pcm: number;
  readonly #packet: number;
  public readonly frame: number;
  public readonly channels: number;

  public constructor(rate: number, channels: number) {
    // The factory instantiates the WebAssembly module synchronously.
    opusModule ??= createOpusScript();
    this.#module = opusModule;
    this.#handler = new this.#module.OpusScriptHandler(rate, channels, opusApplicationAudio);
    this.channels = channels;
    this.frame = (rate * opusFrameMilliseconds) / 1000;
    this.#pcm = this.#allocate(5760 * channels * 4);
    this.#packet = this.#allocate(opusMaxPacket);
  }

  #allocate(bytes: number): number {
    const { _malloc: allocate } = this.#module;
    return allocate(bytes);
  }

  #release(pointer: number) {
    const { _free: release } = this.#module;
    release(pointer);
  }

  #control(request: number, argument: number) {
    const { _encoder_ctl: control } = this.#handler;
    if (control.call(this.#handler, request, argument) !== 0)
      throw new Error(`Opus request ${request} failed`);
  }

  /** Encoder delay in samples, which the decoder discards from the start. */
  public lookahead(): number {
    const result = this.#allocate(4);
    try {
      this.#control(opusGetLookahead, result);
      return this.#module.HEAP32[result >> 2] ?? 0;
    } finally {
      this.#release(result);
    }
  }

  public bitrate(value: number) {
    this.#control(opusSetBitrate, value);
  }

  public encode(pcm: Int16Array): Buffer {
    const heap = this.#module.HEAP16;
    const base = this.#pcm >> 1;
    for (const [index, sample] of pcm.entries()) {
      heap[base + index * 2] = sample & 0xff;
      heap[base + index * 2 + 1] = (sample >> 8) & 0xff;
    }
    const { _encode: encode } = this.#handler;
    const length = encode.call(this.#handler, this.#pcm, pcm.length, this.#packet, this.frame);
    if (length <= 0) throw new Error(`Opus encoding failed: ${length}`);
    return Buffer.from(this.#module.HEAPU8.subarray(this.#packet, this.#packet + length));
  }

  public decode(packet: Uint8Array): Int16Array {
    this.#module.HEAPU8.set(packet, this.#packet);
    const { _decode: decode } = this.#handler;
    const frames = decode.call(this.#handler, this.#packet, packet.length, this.#pcm);
    if (frames < 0) throw new Error(`Opus decoding failed: ${frames}`);
    const heap = this.#module.HEAP16;
    const base = this.#pcm >> 1;
    const output = new Int16Array(frames * this.channels);
    for (let index = 0; index < output.length; index++)
      output[index] =
        ((heap[base + index * 2] ?? 0) & 0xff) | ((heap[base + index * 2 + 1] ?? 0) << 8);
    return output;
  }

  public close() {
    this.#module.OpusScriptHandler.destroy_handler(this.#handler);
    this.#release(this.#pcm);
    this.#release(this.#packet);
  }
}

/**
 * Encodes PCM as 96 kbps Opus in the add-on's sound container, after resampling it to an Opus
 * rate. The container is little-endian:
 *
 * | Offset | Size | Field |
 * | -: | -: | --- |
 * | 0 | 4 | `SAOP` |
 * | 4 | 1 | Version 1 |
 * | 5 | 1 | Channels, 1 or 2 |
 * | 6 | 2 | Pre-skip frames that the decoder discards |
 * | 8 | 4 | Sample rate: 8, 12, 16, 24 or 48 kHz |
 * | 12 | 4 | Frames after pre-skip |
 * | 16 | 4 | Loop start frame |
 * | 20 | 4 | Loop end frame, exclusive; 0 without a loop |
 * | 24 | 4 | Packet count |
 * | 28 | 2 per packet | Packet sizes |
 *
 * The packets follow, each 20 ms. The encoder receives the PCM with trailing silence up to whole
 * packets, so the packet count is exactly `ceil((preSkip + frames) / (rate / 50))`.
 */
export function encodeOpusSound(source: SoundPcm): Buffer {
  const audio = resample(source, opusRate(source.sampleRate));
  const session = new OpusSession(audio.sampleRate, audio.channels);
  try {
    session.bitrate(opusBitrate);
    const preSkip = session.lookahead();
    const { frame, channels } = session;
    const count = Math.ceil((preSkip + audio.samples) / frame);
    const padded = new Int16Array(count * frame * channels);
    padded.set(audio.pcm);
    const packets: Buffer[] = [];
    for (let packet = 0; packet < count; packet++)
      packets.push(
        session.encode(padded.subarray(packet * frame * channels, (packet + 1) * frame * channels)),
      );
    const header = Buffer.alloc(opusHeaderBytes + count * 2);
    header.write(opusSoundMagic, 0, "latin1");
    header.writeUInt8(1, 4);
    header.writeUInt8(channels, 5);
    header.writeUInt16LE(preSkip, 6);
    header.writeUInt32LE(audio.sampleRate, 8);
    header.writeUInt32LE(audio.samples, 12);
    header.writeUInt32LE(audio.loopStart, 16);
    header.writeUInt32LE(audio.loopEnd, 20);
    header.writeUInt32LE(count, 24);
    for (const [index, packet] of packets.entries())
      header.writeUInt16LE(packet.length, opusHeaderBytes + index * 2);
    return Buffer.concat([header, ...packets]);
  } finally {
    session.close();
  }
}

/** Decodes the add-on's Opus container with libopus, for build checks and tests. */
export function decodeOpusSound(bytes: Uint8Array): SoundPcm {
  const data = Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (
    data.length < opusHeaderBytes ||
    data.toString("latin1", 0, 4) !== opusSoundMagic ||
    data[4] !== 1
  )
    throw new Error("Invalid Opus sound header");
  const channels = data.readUInt8(5);
  const preSkip = data.readUInt16LE(6);
  const sampleRate = data.readUInt32LE(8);
  const samples = data.readUInt32LE(12);
  const count = data.readUInt32LE(24);
  const session = new OpusSession(sampleRate, channels);
  try {
    const pcm = new Int16Array((preSkip + samples) * channels);
    let cursor = opusHeaderBytes + count * 2;
    let written = 0;
    for (let packet = 0; packet < count; packet++) {
      const size = data.readUInt16LE(opusHeaderBytes + packet * 2);
      const decoded = session.decode(data.subarray(cursor, cursor + size));
      cursor += size;
      pcm.set(decoded.subarray(0, Math.max(0, pcm.length - written)), written);
      written += decoded.length;
    }
    if (cursor !== data.length || written < pcm.length)
      throw new Error("Invalid Opus sound packets");
    return {
      pcm: pcm.slice(preSkip * channels),
      sampleRate,
      channels,
      samples,
      loopStart: data.readUInt32LE(16),
      loopEnd: data.readUInt32LE(20),
    };
  } finally {
    session.close();
  }
}
