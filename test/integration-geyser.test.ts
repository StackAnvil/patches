import { expect, spyOn, test } from "bun:test";
import { spawn } from "node:child_process";
import { createHash, randomUUID } from "node:crypto";
import { mkdir, mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { crc32, deflateSync } from "node:zlib";
import {
  cachedGeyserArtifact,
  convertedGeyserTexturesMatch,
  geyserConfig,
  geyserEntityUpdatesMatch,
  geyserStartedPattern,
  rgbaPixels,
} from "../src/integration/geyser.ts";
import { connectionFailure, joinedPlayer, waitForJoin } from "../src/integration/join.ts";
import { runGameplayCases, waitForGameplayEvent } from "../src/integration/gameplay-probe.ts";
import { encodeJson } from "../src/guards.ts";
import { expectRejection } from "./helpers/expect-rejection.ts";
import { fixtureZip } from "./helpers/fixture-zip.ts";

test("Geyser joins and disconnects use the Java backend log, including colored names", async () => {
  const player = ".Bedrock_Tester";
  const joined = `[12:00:00 INFO]: \x1b[93m${player} joined the game\x1b[0m`;
  expect(joinedPlayer("java-geyser", joined)).toBe(player);
  expect(
    connectionFailure(
      "java-geyser",
      player,
      `${joined}\n[12:00:01 INFO]: other_player lost connection: Disconnected`,
    ),
  ).toBeUndefined();
  expect(
    connectionFailure(
      "java-geyser",
      player,
      `${joined}\n[12:00:01 INFO]: ${player} lost connection: Disconnected`,
    ),
  ).toBeDefined();
  let polls = 0;
  await expectRejection(
    waitForJoin({
      route: "java-geyser",
      timeoutMs: 100,
      dwellMs: 50,
      pollMs: 1,
      serverLog: () =>
        Promise.resolve(
          ++polls > 1
            ? `${joined}\n[12:00:01 INFO]: ${player} lost connection: Disconnected`
            : joined,
        ),
      clientLog: () => Promise.resolve(""),
      clientAlive: () => true,
    }),
  );
});

test("negative controls require an assertion failure and reject pass or command errors", async () => {
  const event = { id: "chest-transfer", run: "control", phase: "verify", tick: 1 };
  const output = (status: string) =>
    `[ViaBedrock Gameplay Probe] ${JSON.stringify({ ...event, status })}`;
  const control = (status: string) =>
    waitForGameplayEvent(
      "chest-transfer",
      "control",
      "verify",
      () => Promise.resolve(output(status)),
      () => true,
      100,
      1,
      "fail",
    );
  expect(await control("fail")).toMatchObject({ status: "fail" });
  await expectRejection(control("pass"));
  await expectRejection(control("error"));
});

test("a disconnected client stops gameplay and records untouched cases as skipped", async () => {
  const dir = await mkdtemp(join(tmpdir(), "stackanvil-geyser-"));
  const server = spawn(process.execPath, ["-e", "await Bun.stdin.text()"], {
    stdio: ["pipe", "ignore", "ignore"],
  });
  const closed = new Promise<void>((resolve) => {
    server.once("close", () => resolve());
  });
  const commands = spyOn(server.stdin, "write");
  let inputs = 0;
  try {
    const serverLog = join(dir, "server.log");
    await writeFile(serverLog, "");
    await expectRejection(
      runGameplayCases(["custom-entity-attack", "complex-world", "chest-transfer"], {
        server,
        serverLog,
        clientAlive: () => true,
        artifactDir: dir,
        ui: () => {
          inputs++;
          return Promise.resolve("");
        },
        connectionError: () => Promise.resolve("The proxy disconnected the client."),
      }),
      "1/1 attempted gameplay cases failed; 2 skipped",
    );
    const results = JSON.parse(await readFile(join(dir, "gameplay-results.json"), "utf8"));
    expect(
      results.map(({ id, status }: { id: string; status: string }) => ({ id, status })),
    ).toEqual([
      { id: "custom-entity-attack", status: "fail" },
      { id: "complex-world", status: "skip" },
      { id: "chest-transfer", status: "skip" },
    ]);
    expect(inputs).toBe(0);
    expect(commands).not.toHaveBeenCalled();
  } finally {
    commands.mockRestore();
    server.kill();
    await closed;
    await rm(dir, { recursive: true, force: true });
  }
});

test("fixture downloads replace a truncated cached artifact and reject corrupted bytes", async () => {
  const dir = await mkdtemp(join(tmpdir(), "stackanvil-geyser-cache-"));
  const bytes = new Uint8Array([1, 2, 3, 4]);
  const pin = {
    url: "https://example.invalid/geyser.jar",
    sha256: createHash("sha256").update(bytes).digest("hex"),
  };
  const file = join(dir, `geyser-${pin.sha256}.jar`);
  let body = bytes;
  let downloads = 0;
  const download = (async () => {
    downloads++;
    return new Response(body);
  }) as unknown as typeof fetch;
  try {
    await writeFile(file, bytes.subarray(0, 2));
    expect(await cachedGeyserArtifact(file, pin, download)).toBe(file);
    expect(new Uint8Array(await readFile(file))).toEqual(bytes);
    await cachedGeyserArtifact(file, pin, download);
    expect(downloads).toBe(1);
    await rm(file);
    body = new Uint8Array([1, 2, 7, 4]);
    await expectRejection(cachedGeyserArtifact(file, pin, download), "checksum mismatch");
    expect(await Bun.file(file).exists()).toBe(false);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }
});

test("Geyser startup waits for its loopback NetherNet signaling endpoint", () => {
  expect(
    geyserStartedPattern.test(
      "[02:48:46 INFO]: [Geyser-Spigot] Built-in signaling started on http://127.0.0.1:19460",
    ),
  ).toBe(true);
  expect(
    geyserStartedPattern.test(
      "[02:48:46 INFO]: [Geyser-Spigot] Built-in signaling started on http://0.0.0.0:19460",
    ),
  ).toBe(false);
});

test("Geyser rejects invalid ports before creating a server configuration", () => {
  for (const port of [0, -1, 65536, 1.5, NaN]) expect(() => geyserConfig(port)).toThrow();
});

test("custom entity checks require the correct actor and changed property", () => {
  const uuid = randomUUID();
  const log = `[StackAnvil Geyser Probe] entity=${uuid} phase=1 health=0.8`;
  expect(geyserEntityUpdatesMatch("custom-entity-interact", { uuid, phase: 1 }, log)).toBe(true);
  expect(
    geyserEntityUpdatesMatch("custom-entity-interact", { uuid: randomUUID(), phase: 1 }, log),
  ).toBe(false);
  expect(geyserEntityUpdatesMatch("custom-entity-interact", { uuid, phase: 0 }, log)).toBe(false);
  expect(geyserEntityUpdatesMatch("custom-entity-attack", { uuid, health: 16 }, log)).toBe(true);
  expect(geyserEntityUpdatesMatch("custom-entity-attack", { uuid, health: 20 }, log)).toBe(false);
});

test("stress checks require repeated phase updates for every fixture entity", () => {
  const entityIds = Array.from({ length: 24 }, () => randomUUID());
  const records = entityIds.map((uuid) =>
    [0, 1]
      .map((phase) => `[StackAnvil Geyser Probe] entity=${uuid} phase=${phase} health=1.0`)
      .join("\n"),
  );
  expect(geyserEntityUpdatesMatch("complex-world", { entityIds }, records.join("\n"))).toBe(true);
  expect(
    geyserEntityUpdatesMatch("complex-world", { entityIds }, records.slice(1).join("\n")),
  ).toBe(false);
  expect(
    geyserEntityUpdatesMatch(
      "complex-world",
      { entityIds: Array(24).fill(entityIds[0]) },
      records.join("\n"),
    ),
  ).toBe(false);
});

/** Encodes RGBA rows with the Sub filter, unlike the fixture files, as a re-encoding converter might. */
function subFilteredPng(pixels: Uint8Array, width: number): Buffer {
  const stride = width * 4;
  const rows: number[] = [];
  for (let y = 0; y < pixels.length / stride; y++) {
    rows.push(1);
    for (let x = 0; x < stride; x++)
      rows.push(
        ((pixels[y * stride + x] ?? 0) - (x >= 4 ? (pixels[y * stride + x - 4] ?? 0) : 0) + 256) %
          256,
      );
  }
  const chunk = (type: string, body: Buffer) => {
    const header = Buffer.alloc(8);
    header.writeUInt32BE(body.length);
    header.write(type, 4, "latin1");
    const checksum = Buffer.alloc(4);
    checksum.writeUInt32BE(crc32(Buffer.concat([header.subarray(4), body])));
    return Buffer.concat([header, body, checksum]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width);
  header.writeUInt32BE(pixels.length / stride, 4);
  header.set([8, 6, 0, 0, 0], 8);
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", header),
    chunk("IDAT", deflateSync(Buffer.from(rows))),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

test("converted Geyser textures match across the base pack and the block supplement", async () => {
  const textures = join(
    import.meta.dir,
    "..",
    "test-packs",
    "java-probe",
    "resource_pack",
    "textures",
  );
  const read = async (name: string) => new Uint8Array(await readFile(join(textures, name)));
  const block = rgbaPixels(await read("blocks/probe_block.png"));
  if (!block) throw new Error("The probe block texture is not 8-bit RGBA.");
  const faces = ["down", "east", "north", "south", "up", "west"];
  const base = fixtureZip({
    "assets/viabedrock/models/item_textures/stackanvil_probe_token/0.json": encodeJson({
      textures: { layer0: "viabedrock:item/item_textures/items/probe_token" },
    }),
    "assets/viabedrock/textures/item/item_textures/items/probe_token.png":
      await read("items/probe_token.png"),
    "assets/viabedrock/textures/item/entities/entity/probe.png": await read("entity/probe.png"),
    "assets/viabedrock/models/entities/stackanvil/probe_entity/default_default.json": encodeJson({
      textures: Object.fromEntries(
        faces.map((face) => [face.toUpperCase(), "viabedrock:item/entities/entity/probe"]),
      ),
    }),
  });
  const supplement = (pixels: Uint8Array, north = "viabedrock:block/custom/shared/0123") =>
    fixtureZip({
      "assets/viabedrock/models/block/custom/slot_680.json": encodeJson({
        textures: {
          ...Object.fromEntries(faces.map((face) => [face, "viabedrock:block/custom/shared/0123"])),
          north,
        },
      }),
      "assets/viabedrock/textures/block/custom/shared/0123.png": subFilteredPng(pixels, 16),
    });
  const changed = block.slice();
  changed[3] = changed[3] === 255 ? 254 : 255;
  const dir = await mkdtemp(join(tmpdir(), "stackanvil-geyser-packs-"));
  const converted = join(dir, "viabedrock", "server_packs", "converted");
  try {
    await mkdir(converted, { recursive: true });
    await writeFile(join(converted, "base.zip"), base);
    await writeFile(join(converted, "blocks.zip"), supplement(block));
    expect(await convertedGeyserTexturesMatch(dir)).toBe(true);
    await writeFile(
      join(converted, "blocks.zip"),
      supplement(block, "viabedrock:block/custom/missing"),
    );
    expect(await convertedGeyserTexturesMatch(dir)).toBe(false);
    await writeFile(join(converted, "blocks.zip"), supplement(changed));
    expect(await convertedGeyserTexturesMatch(dir)).toBe(false);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }
});
