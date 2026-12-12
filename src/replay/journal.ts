import { stat, readFile } from "node:fs/promises";
import { createHash } from "node:crypto";
import { Number as Num } from "effect";

export const journalMagic = 0x53_42_52_31;
export const maxJournalBytes = 512 * 1024 * 1024;
const maxJournalEntries = 3_000_000;
export interface PacketSummary {
  protocol: number;
  clientbound: number;
  serverbound: number;
  elapsedSeconds: number;
  ids: Record<number, number>;
  serverboundIds: Record<number, number>;
  reachedStartGame: boolean;
  reachedSpawn: boolean;
  reachedGameplay: boolean;
  /** First packet times from the journal clock. Missing events stay absent on partial joins. */
  joinMs: {
    resourcePackStack?: number;
    stackResponse?: number;
    startGame?: number;
    firstLevelChunk?: number;
    firstSubChunkRequest?: number;
    firstSubChunk?: number;
    playerSpawn?: number;
    firstMovement?: number;
    initialized?: number;
    gameplay?: number;
  };
  sceneSha256: string;
}

/** Read packet boundaries without exposing player, chat, skin, or token payloads. */
export function summarizeJournal(bytes: Buffer): PacketSummary {
  if (
    !Num.between(bytes.length, { minimum: 8, maximum: maxJournalBytes }) ||
    bytes.readUInt32BE(0) !== journalMagic
  )
    throw new Error("Invalid packet journal header.");
  const result: PacketSummary = {
    protocol: bytes.readUInt32BE(4),
    clientbound: 0,
    serverbound: 0,
    elapsedSeconds: 0,
    ids: {},
    serverboundIds: {},
    reachedStartGame: false,
    reachedSpawn: false,
    reachedGameplay: false,
    joinMs: {},
    sceneSha256: "",
  };
  const scene = createHash("sha256");
  let offset = 8;
  let previous = -1n;
  let count = 0;
  while (offset < bytes.length) {
    if (offset + 13 > bytes.length) throw new Error("Truncated packet journal entry.");
    const direction = bytes.readUInt8(offset);
    const nanos = bytes.readBigInt64BE(offset + 1);
    const length = bytes.readInt32BE(offset + 9);
    offset += 13;
    if (
      direction > 1 ||
      nanos < previous ||
      length < 1 ||
      length > 32 * 1024 * 1024 ||
      offset + length > bytes.length ||
      ++count > maxJournalEntries
    )
      throw new Error("Invalid packet journal entry.");
    let header = 0;
    let width = 0;
    for (; width < Math.min(5, length); width++) {
      const part = bytes.readUInt8(offset + width);
      header += (part & 127) * 2 ** (width * 7);
      if (!(part & 128)) break;
    }
    if (width >= Math.min(5, length) || header > 0x3f_ff)
      throw new Error("Invalid Bedrock packet ID.");
    const id = header & 0x3_ff;
    if (direction === 1 ? [3, 143].includes(id) : [1, 4, 94, 193].includes(id))
      throw new Error("Authentication packet in journal.");
    const timeMs = Number(nanos) / 1e6;
    if (direction === 1) {
      result.clientbound++;
      result.ids[id] = (result.ids[id] ?? 0) + 1;
      if (id === 7) result.joinMs.resourcePackStack ??= timeMs;
      if (id === 11) result.joinMs.startGame ??= timeMs;
      if (id === 58) result.joinMs.firstLevelChunk ??= timeMs;
      if (id === 174) result.joinMs.firstSubChunk ??= timeMs;
      if (id === 2 && length === width + 5 && bytes.readInt32BE(offset + width + 1) === 3)
        result.joinMs.playerSpawn ??= timeMs;
      if (![2, 5, 6, 7, 82, 83, 85, 115].includes(id)) {
        scene.update(bytes.subarray(offset - 4, offset));
        scene.update(bytes.subarray(offset, offset + length));
      }
    } else {
      result.serverbound++;
      result.serverboundIds[id] = (result.serverboundIds[id] ?? 0) + 1;
      if (id === 8 && result.joinMs.resourcePackStack !== undefined)
        result.joinMs.stackResponse ??= timeMs;
      if (id === 175) result.joinMs.firstSubChunkRequest ??= timeMs;
      if (id === 113) result.joinMs.initialized ??= timeMs;
      if (id === 144 || id === 19) {
        result.joinMs.firstMovement ??= timeMs;
        if (result.joinMs.initialized !== undefined) result.joinMs.gameplay ??= timeMs;
      }
    }
    previous = nanos;
    result.elapsedSeconds = Number(nanos) / 1e9;
    offset += length;
  }
  result.reachedStartGame = result.joinMs.startGame !== undefined;
  result.reachedSpawn = result.joinMs.playerSpawn !== undefined;
  result.reachedGameplay = result.joinMs.gameplay !== undefined;
  result.sceneSha256 = scene.digest("hex");
  return result;
}

export async function inspectJournal(file: string): Promise<PacketSummary> {
  if ((await stat(file)).size > maxJournalBytes)
    throw new Error("Packet journal exceeded its size limit.");
  return summarizeJournal(await readFile(file));
}
