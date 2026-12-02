import { createHash } from "node:crypto";
import { mkdtemp, readdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { crc32 } from "node:zlib";
import { expect, spyOn, test } from "bun:test";
import {
  assertNoPatchedModCollisions,
  assertPackDestinations,
  inspectPinnedModpack,
  packOverrides,
  removePreviousPackFiles,
  replacePackFiles,
  updateModpack,
  validatePackIndex,
  verifiedDownload,
} from "../src/integration/modpack.ts";
import { root } from "../src/model.ts";
import { zipEntries } from "../src/zip.ts";

const target = { minecraft: "26.3", fabricLoader: "0.19.5" };

function index(path = "mods/example.jar") {
  return {
    formatVersion: 1,
    game: "minecraft",
    versionId: "15.0.0-alpha.3",
    dependencies: { minecraft: target.minecraft, "fabric-loader": target.fabricLoader },
    files: [
      {
        path,
        downloads: ["https://cdn.modrinth.com/example.jar"],
        hashes: { sha512: "a".repeat(128) },
      },
    ],
  };
}

test("rejects incompatible loaders and archive path escapes", () => {
  expect(() => validatePackIndex(index(), { ...target, fabricLoader: "0.19.6" })).toThrow();
  expect(() => validatePackIndex(index("mods/../options.txt"), target)).toThrow();
});

test("rejects missing download hashes", () => {
  const pack = index();
  pack.files[0]!.hashes.sha512 = "";
  expect(() => validatePackIndex(pack, target)).toThrow();
});

test("the pinned modpack archive matches its lock and contains client files", async () => {
  const pack = await inspectPinnedModpack();
  expect(pack.files).toBeGreaterThan(0);
  expect(pack.overrides).toBeGreaterThan(0);
});

test("replaces a pinned mod without keeping both versions or mutating the baseline", () => {
  const original = validatePackIndex(index(), target);
  const replacement = { ...original.files[0]!, path: "mods/replacement.jar" };
  expect(replacePackFiles(original, { "mods/example.jar": replacement }).files).toEqual([
    replacement,
  ]);
  expect(original.files).toEqual(index().files);
  expect(() => replacePackFiles(original, { "mods/missing.jar": replacement })).toThrow();
  expect(() =>
    replacePackFiles(original, { "mods/example.jar": { ...replacement, path: "../escape.jar" } }),
  ).toThrow();
  original.files.push({ ...replacement });
  expect(() => replacePackFiles(original, { "mods/example.jar": replacement })).toThrow();
});

/** Builds a stored ZIP in memory so the tests do not depend on a host zip or unzip binary. */
function fixtureZip(files: Readonly<Record<string, string | Uint8Array>>): Buffer {
  const local: Buffer[] = [];
  const central: Buffer[] = [];
  let offset = 0;
  for (const [path, content] of Object.entries(files)) {
    const name = Buffer.from(path);
    const bytes = typeof content === "string" ? Buffer.from(content) : Buffer.from(content);
    const checksum = crc32(bytes);
    const header = Buffer.alloc(30);
    header.writeUInt32LE(0x04_03_4b_50);
    header.writeUInt16LE(20, 4);
    header.writeUInt16LE(0x8_00, 6);
    header.writeUInt16LE(33, 12);
    header.writeUInt32LE(checksum, 14);
    header.writeUInt32LE(bytes.length, 18);
    header.writeUInt32LE(bytes.length, 22);
    header.writeUInt16LE(name.length, 26);
    const directory = Buffer.alloc(46);
    directory.writeUInt32LE(0x02_01_4b_50);
    directory.writeUInt16LE(20, 4);
    directory.writeUInt16LE(20, 6);
    directory.writeUInt16LE(0x8_00, 8);
    directory.writeUInt16LE(33, 12);
    directory.writeUInt16LE(33, 14);
    directory.writeUInt32LE(checksum, 16);
    directory.writeUInt32LE(bytes.length, 20);
    directory.writeUInt32LE(bytes.length, 24);
    directory.writeUInt16LE(name.length, 28);
    directory.writeUInt32LE(offset, 42);
    local.push(header, name, bytes);
    central.push(directory, name);
    offset += header.length + name.length + bytes.length;
  }
  const directory = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06_05_4b_50);
  end.writeUInt16LE(Object.keys(files).length, 8);
  end.writeUInt16LE(Object.keys(files).length, 10);
  end.writeUInt32LE(directory.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...local, directory, end]);
}

async function withPack(
  files: Readonly<Record<string, string | Uint8Array>>,
  run: (pack: string, archive: ReturnType<typeof zipEntries>) => void | Promise<void>,
) {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-mrpack-"));
  try {
    const pack = join(directory, "pack.mrpack");
    await writeFile(pack, fixtureZip(files));
    await run(pack, zipEntries(await readFile(pack)));
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
}

test("reads override names with bracket characters literally", async () => {
  await withPack(
    {
      "overrides/config/a[1].txt": "bracket",
      "overrides/config/a1.txt": "plain",
      "overrides/config/b.txt": "star",
    },
    (_pack, archive) => {
      const overrides = packOverrides(archive);
      const text = (path: string) => Buffer.from(overrides.get(path) ?? []).toString("utf8");
      expect(text("config/a[1].txt")).toBe("bracket");
      expect(text("config/a1.txt")).toBe("plain");
      expect(text("config/b.txt")).toBe("star");
    },
  );
});

test("client overrides replace shared overrides even when the archive lists them first", async () => {
  await withPack(
    {
      "client-overrides/options.txt": "client",
      "overrides/options.txt": "shared",
      "overrides/config/shared.txt": "kept",
    },
    (_pack, archive) => {
      const overrides = packOverrides(archive);
      expect(
        Object.fromEntries(
          [...overrides].map(([path, bytes]) => [path, Buffer.from(bytes).toString("utf8")]),
        ),
      ).toEqual({
        "options.txt": "client",
        "config/shared.txt": "kept",
      });
    },
  );
});

test("rejects override entries whose names Windows cannot store", async () => {
  await withPack({ "overrides/config/a:b.txt": "colon" }, (_pack, archive) => {
    expect(() => packOverrides(archive)).toThrow("Unsafe modpack override path");
  });
});

function rejectsDestinations(destinations: string[], managed: string[] = []) {
  return () => {
    assertPackDestinations(destinations, managed);
  };
}

test("rejects Windows aliases and case-equivalent destinations before install", () => {
  expect(rejectsDestinations(["mods/a:b.jar"])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["mods/CON.jar"])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["mods/COM¹.json"])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["mods/lpt³.txt"])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["mods/name."])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["mods/../escape.jar"])).toThrow("Unsafe modpack destination path");
  expect(rejectsDestinations(["Mods/example.jar", "mods/EXAMPLE.jar"])).toThrow(
    "collide on Windows",
  );
  expect(rejectsDestinations(["Mods/example.jar"], ["example.jar"])).toThrow(
    "would replace patched StackAnvil mod example.jar",
  );
  expect(rejectsDestinations(["mods/example.jar"], ["a:b.jar"])).toThrow(
    "Unsafe StackAnvil managed mod path",
  );
  // The exact same relative path is a replacement, not a collision.
  expect(rejectsDestinations(["mods/example.jar", "mods/example.jar"])).not.toThrow();
});

test("rejects a file destination that is also another destination's parent directory", () => {
  expect(rejectsDestinations(["config/example", "Config/Example/sub.txt"])).toThrow(
    "collide on Windows",
  );
  expect(rejectsDestinations(["mods", "mods/foo.jar"])).toThrow("collide on Windows");
  expect(rejectsDestinations(["mods"], ["foo.jar"])).toThrow(
    "conflicts with patched StackAnvil mod foo.jar",
  );
  expect(rejectsDestinations(["mods/foo.jar/readme.txt"], ["foo.jar"])).toThrow(
    "conflicts with patched StackAnvil mod foo.jar",
  );
  // Names that share a string prefix without a path-component boundary are separate files.
  expect(rejectsDestinations(["config/example", "config/example2"])).not.toThrow();
});

test("rejects an unsafe previous modpack record before removing any installed file", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-modpack-instance-"));
  try {
    await writeFile(join(directory, "options.txt"), "kept");
    await expect(
      removePreviousPackFiles(directory, ["options.txt", "config/../../escape.txt"]),
    ).rejects.toThrow("Unsafe path in installed modpack record: config/../../escape.txt");
    expect(await readFile(join(directory, "options.txt"), "utf8")).toBe("kept");
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("accepts a cached download whose index spells the SHA-512 in uppercase", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-mrpack-cache-"));
  try {
    const file = join(directory, "example.jar");
    await writeFile(file, "cached mod");
    const hash = createHash("sha512").update("cached mod").digest("hex").toUpperCase();
    const pack = index();
    pack.files[0]!.hashes.sha512 = hash;
    expect(validatePackIndex(pack, target).files[0]!.hashes.sha512).toBe(hash);
    // No download URLs: only the verified cached file can satisfy this request.
    await verifiedDownload([], file, hash);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("a downloaded modpack that fails validation leaves no file in the tracked modpack directory", async () => {
  const modpacks = join(root, "integration", "modpacks");
  const before = (await readdir(modpacks)).toSorted();
  const pinned = await readFile(join(modpacks, "fabulously-optimized.mrpack"));
  await withPack(
    { "modrinth.index.json": JSON.stringify({ ...index(), dependencies: { minecraft: "26.3" } }) },
    async (pack) => {
      const bytes = await readFile(pack);
      const sha512 = createHash("sha512").update(bytes).digest("hex");
      const cached = join(root, ".stackanvil", "integration", "cache", "modpack", sha512);
      const version = {
        id: "fake",
        version_number: "15.0.0-alpha.3",
        files: [
          {
            filename: "pack.mrpack",
            url: "https://cdn.modrinth.com/pack.mrpack",
            primary: true,
            hashes: { sha512 },
          },
        ],
      };
      const fetch = spyOn(globalThis, "fetch").mockImplementation((async (
        url: string | URL | Request,
      ) =>
        String(url).startsWith("https://api.modrinth.com/")
          ? Response.json([version])
          : new Response(bytes)) as typeof globalThis.fetch);
      try {
        await expect(updateModpack()).rejects.toThrow("does not specify a Fabric loader");
      } finally {
        fetch.mockRestore();
        await rm(cached, { force: true });
      }
    },
  );
  expect((await readdir(modpacks)).toSorted()).toEqual(before);
  expect((await readFile(join(modpacks, "fabulously-optimized.mrpack"))).equals(pinned)).toBe(true);
});

test("a downloaded modpack with clashing destinations never replaces the pinned pack or lock", async () => {
  const modpacks = join(root, "integration", "modpacks");
  const pinnedPack = await readFile(join(modpacks, "fabulously-optimized.mrpack"));
  const pinnedLock = await readFile(join(modpacks, "fabulously-optimized.json"));
  const colliding = index();
  colliding.files = [
    {
      path: "config/example",
      downloads: ["https://cdn.modrinth.com/example"],
      hashes: { sha512: "a".repeat(128) },
    },
    {
      path: "Config/Example/sub.txt",
      downloads: ["https://cdn.modrinth.com/sub.txt"],
      hashes: { sha512: "a".repeat(128) },
    },
  ];
  await withPack({ "modrinth.index.json": JSON.stringify(colliding) }, async (pack) => {
    const bytes = await readFile(pack);
    const sha512 = createHash("sha512").update(bytes).digest("hex");
    const cached = join(root, ".stackanvil", "integration", "cache", "modpack", sha512);
    const version = {
      id: "fake",
      version_number: "15.0.0-alpha.3",
      files: [
        {
          filename: "pack.mrpack",
          url: "https://cdn.modrinth.com/pack.mrpack",
          primary: true,
          hashes: { sha512 },
        },
      ],
    };
    const fetch = spyOn(globalThis, "fetch").mockImplementation((async (
      url: string | URL | Request,
    ) =>
      String(url).startsWith("https://api.modrinth.com/")
        ? Response.json([version])
        : new Response(bytes)) as typeof globalThis.fetch);
    try {
      await expect(updateModpack()).rejects.toThrow("collide on Windows");
    } finally {
      fetch.mockRestore();
      await rm(cached, { force: true });
    }
  });
  expect((await readFile(join(modpacks, "fabulously-optimized.mrpack"))).equals(pinnedPack)).toBe(
    true,
  );
  expect((await readFile(join(modpacks, "fabulously-optimized.json"))).equals(pinnedLock)).toBe(
    true,
  );
});

test("rejects a ViaFabricPlus jar that the pack ships as a mods/ override", async () => {
  await withPack({ "fabric.mod.json": JSON.stringify({ id: "viafabricplus" }) }, async (jar) => {
    const bytes = new Uint8Array(await readFile(jar));
    await expect(
      assertNoPatchedModCollisions(new Map([["mods/ViaFabricPlus.jar", bytes]])),
    ).rejects.toThrow("includes viafabricplus");
    await assertNoPatchedModCollisions(new Map([["config/ViaFabricPlus.jar", bytes]]));
  });
  await withPack({ "fabric.mod.json": JSON.stringify({ id: "sodium" }) }, async (jar) => {
    await assertNoPatchedModCollisions(
      new Map([["mods/sodium.jar", new Uint8Array(await readFile(jar))]]),
    );
  });
});
