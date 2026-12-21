import { expect, test } from "bun:test";
import { mkdtemp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { waitForGameplayScene } from "../src/replay/cli.ts";

test("native capture gets the full requested window after delayed login and gameplay readiness", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-native-ready-"));
  let now = 0;
  let readyAt: number | undefined;
  try {
    const result = await waitForGameplayScene(
      {
        directory,
        setupMilliseconds: 300_000,
        sceneMilliseconds: 20_000,
        interrupted: async () => undefined,
        onReady: () => {
          readyAt = now;
        },
      },
      {
        now: () => now,
        sleep: async (milliseconds) => {
          now += milliseconds;
          if (now === 500) await writeFile(join(directory, "packets.sbr"), "SBR1");
          if (now === 31_000)
            await writeFile(join(directory, "gameplay-ready"), new Uint8Array([1]));
        },
      },
    );
    expect(result).toBe("complete");
    expect(readyAt).toBe(31_000);
    expect(now).toBe(51_000);
  } finally {
    await rm(directory, { recursive: true });
  }
});

test("relay exit near the deadline interrupts the scene and leaves its journal available", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-native-exited-"));
  const journal = join(directory, "packets.sbr");
  let now = 0;
  try {
    await writeFile(journal, "partial recording");
    await writeFile(join(directory, "gameplay-ready"), new Uint8Array([1]));
    const result = await waitForGameplayScene(
      {
        directory,
        setupMilliseconds: 300_000,
        sceneMilliseconds: 20_000,
        interrupted: async () => (now >= 19_900 ? "relay-ended" : undefined),
        onReady: () => {},
      },
      {
        now: () => now,
        sleep: async (milliseconds) => {
          now += milliseconds;
        },
      },
    );
    expect(result).toBe("relay-ended");
    expect(await readFile(journal, "utf8")).toBe("partial recording");
  } finally {
    await rm(directory, { recursive: true });
  }
});

test("a transfer reaches gameplay readiness from a later connection marker", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-native-transfer-"));
  const connection = join(directory, "connection-2");
  let now = 0;
  let readyAt: number | undefined;
  try {
    await mkdir(connection);
    const result = await waitForGameplayScene(
      {
        directory,
        setupMilliseconds: 300_000,
        sceneMilliseconds: 20_000,
        interrupted: async () => undefined,
        onReady: () => {
          readyAt = now;
        },
      },
      {
        now: () => now,
        sleep: async (milliseconds) => {
          now += milliseconds;
          if (now === 1_500)
            await writeFile(join(connection, "gameplay-ready"), new Uint8Array([1]));
        },
      },
    );
    expect(result).toBe("complete");
    expect(readyAt).toBe(1_500);
    expect(now).toBe(21_500);
  } finally {
    await rm(directory, { recursive: true });
  }
});

test("accepts a readiness marker written during the final setup poll", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-native-boundary-"));
  let now = 0;
  let readyAt: number | undefined;
  try {
    const result = await waitForGameplayScene(
      {
        directory,
        setupMilliseconds: 1_000,
        sceneMilliseconds: 2_000,
        interrupted: async () => undefined,
        onReady: () => {
          readyAt = now;
        },
      },
      {
        now: () => now,
        sleep: async (milliseconds) => {
          now += milliseconds;
          if (now === 1_000)
            await writeFile(join(directory, "gameplay-ready"), new Uint8Array([1]));
        },
      },
    );
    expect(result).toBe("complete");
    expect(readyAt).toBe(1_000);
    expect(now).toBe(3_000);
  } finally {
    await rm(directory, { recursive: true });
  }
});

test("native pack progress reports new files only during setup and preserves the gameplay window", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-pack-progress-"));
  const cache = join(directory, "packcache");
  const progress: number[] = [];
  let now = 0;
  try {
    const result = await waitForGameplayScene(
      {
        directory,
        setupMilliseconds: 60_000,
        sceneMilliseconds: 20_000,
        interrupted: async () => undefined,
        nativePacks: { directory: cache, onProgress: (files) => { progress.push(files); } },
        onReady: () => { expect(now).toBe(45_000); },
      },
      {
        now: () => now,
        sleep: async (milliseconds) => {
          now += milliseconds;
          if (now === 15_000) {
            await mkdir(join(cache, "pack"), { recursive: true });
            await writeFile(join(cache, "pack/manifest.json"), "{}");
          }
          if (now === 35_000) await writeFile(join(cache, "pack/icon.png"), "");
          if (now === 45_000) await writeFile(join(directory, "gameplay-ready"), "");
          if (now === 46_000) await writeFile(join(cache, "late"), "");
        },
      },
    );
    expect(result).toBe("complete");
    expect(progress).toEqual([1, 2]);
    expect(now).toBe(65_000);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
