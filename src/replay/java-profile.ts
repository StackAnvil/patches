import { copyPrismAccounts, prismAccountBackup } from "../prism-accounts.ts";
import { constants } from "node:fs";
import {
  chmod,
  cp,
  lstat,
  mkdir,
  readFile,
  readdir,
  readlink,
  realpath,
  rename,
  rm,
  statfs,
  writeFile,
} from "node:fs/promises";
import { isAbsolute, join, relative, resolve, sep } from "node:path";
import { requirePrivateCopySpace } from "../copy-space.ts";
import { errorCode, isRecord } from "../guards.ts";

/** Unattended joins cannot answer the preset or pack download prompts. */
export function replayBedrockSettings(previous: unknown, client: "addon" | "proxy") {
  return {
    ...(isRecord(previous) ? previous : {}),
    ...(client === "addon" ? { feel_preset_chosen: true } : {}),
    resource_pack_downloads: "ALL",
  };
}

function inside(directory: string, path: string): boolean {
  const name = relative(directory, path);
  return name !== ".." && !name.startsWith(`..${sep}`) && !isAbsolute(name);
}

function insideName(directory: string, path: string): string | undefined {
  const name = relative(directory, path);
  if (name === "" || name === ".." || name.startsWith(`..${sep}`) || isAbsolute(name))
    return undefined;
  return name;
}

async function validateTree(directory: string, path = directory): Promise<number> {
  const state = await lstat(path);
  if (state.isSymbolicLink()) {
    const link = await readlink(path);
    if (
      isAbsolute(link) ||
      !inside(directory, resolve(path, "..", link)) ||
      !inside(directory, await realpath(path))
    ) {
      throw new Error("Prism source contains an external symlink.");
    }
  } else if (state.isDirectory()) {
    let bytes = 0;
    for (const entry of await readdir(path))
      bytes += await validateTree(directory, join(path, entry));
    return bytes;
  } else if (!state.isFile()) {
    throw new Error("Prism source contains an unsupported filesystem entry.");
  }
  return state.isFile() ? state.size : 0;
}

async function validateProfileInput(path: string): Promise<void> {
  const state = await lstat(path);
  if (state.isSymbolicLink())
    throw new Error("Replay profile inputs cannot contain write-through symlinks.");
  if (state.isDirectory()) {
    for (const name of await readdir(path)) await validateProfileInput(join(path, name));
  } else if (!state.isFile()) throw new Error("Unsupported replay profile input.");
}

export async function validateReplayProfile(source: string): Promise<void> {
  if ((await realpath(source)) !== source)
    throw new Error("Replay profile source cannot be a symlink.");
  for (const path of [
    "instance.cfg",
    "mmc-pack.json",
    "minecraft/options.txt",
    "minecraft/config",
  ]) {
    try {
      await validateProfileInput(join(source, path));
    } catch (error) {
      if (errorCode(error) !== "ENOENT" || path === "instance.cfg" || path === "mmc-pack.json")
        throw error;
    }
  }
}

export async function privateReplayJavaPath(
  source: string,
  target: string,
  configured: string,
): Promise<string> {
  const sourceJava = join(source, "java");
  // Prism can save a path through an integration run's symlink to its Java directory.
  const resolvedName = insideName(sourceJava, await realpath(configured));
  if (resolvedName === undefined) {
    throw new Error("Replay Java executable must come from the copied Prism runtime.");
  }
  const privateJava = join(target, "java");
  const path = join(privateJava, insideName(sourceJava, configured) ?? resolvedName);
  if (!inside(privateJava, await realpath(path)))
    throw new Error("Copied Java executable escaped its private runtime.");
  return path;
}

export async function rebindReplayJavaConfig(
  path: string,
  source: string,
  target: string,
): Promise<void> {
  const cfg = await readFile(path, "utf8");
  const configured = /^JavaPath=(.+)$/mu.exec(cfg)?.[1];
  if (!configured) return;
  const java = await privateReplayJavaPath(source, target, configured);
  await writeFile(path, cfg.replace(/^JavaPath=.+$/mu, `JavaPath=${java}`), { mode: 0o600 });
}

/**
 * Start a JDK Flight Recording with the profiling settings when the client launches and keep it at
 * exit. The instance overrides Prism's global JVM arguments, so keep any instance arguments.
 */
export async function enableReplayFlightRecording(path: string, recording: string): Promise<void> {
  if (/[\s,="\\]/u.test(recording))
    throw new Error("The flight recording path cannot contain spaces, commas, quotes, or '='.");
  const cfg = await readFile(path, "utf8");
  // Prism stores settings with QSettings, which reads an unquoted value with commas as a list.
  const existing = (/^JvmArgs=(.*)$/mu.exec(cfg)?.[1]?.trim() ?? "").replace(/^"(.*)"$/u, "$1");
  const flag = `-XX:StartFlightRecording=settings=profile,dumponexit=true,filename=${recording}`;
  const args = `"${[existing, flag].filter(Boolean).join(" ")}"`;
  let updated = /^JvmArgs=.*$/mu.test(cfg)
    ? cfg.replace(/^JvmArgs=.*$/mu, `JvmArgs=${args}`)
    : `${cfg.trimEnd()}\nJvmArgs=${args}\n`;
  updated = /^OverrideJavaArgs=.*$/mu.test(updated)
    ? updated.replace(/^OverrideJavaArgs=.*$/mu, "OverrideJavaArgs=true")
    : `${updated.trimEnd()}\nOverrideJavaArgs=true\n`;
  await writeFile(path, updated, { mode: 0o600 });
}

/** Register only a newly created private game; call its release after owned processes stop. */
export async function prepareReplayInstanceCleanup(
  prism: string,
  game: string,
): Promise<() => Promise<void>> {
  const parts = relative(prism, game).split(sep);
  const [instances, instance, minecraft] = parts;
  if (
    parts.length !== 3 ||
    instances !== "instances" ||
    instance === undefined ||
    instance === ".." ||
    minecraft !== "minecraft"
  ) {
    throw new Error("Replay game must belong to the private Prism directory.");
  }
  const paths = [prism, join(prism, "instances"), join(prism, "instances", instance), game];
  const owners = await Promise.all(
    paths.map(async (path) => {
      const identity = await lstat(path);
      if (!identity.isDirectory() || identity.isSymbolicLink() || (await realpath(path)) !== path) {
        throw new Error("Replay game must use real private directories.");
      }
      return { path, identity };
    }),
  );
  return async () => {
    for (const { path, identity } of owners) {
      const current = await lstat(path);
      if (
        !current.isDirectory() ||
        current.isSymbolicLink() ||
        current.dev !== identity.dev ||
        current.ino !== identity.ino ||
        (await realpath(path)) !== path
      ) {
        throw new Error("Replay game directory changed; cache cleanup refused.");
      }
    }
    await rm(join(game, "mods"), { recursive: true, force: true });
    const downloads = join(game, "downloads");
    let entries: string[] = [];
    try {
      const state = await lstat(downloads);
      if (!state.isDirectory() || state.isSymbolicLink())
        throw new Error("Replay download cache is not a real directory.");
      entries = await readdir(downloads);
    } catch (error) {
      if (errorCode(error) !== "ENOENT") throw error;
    }
    for (const entry of entries) {
      if (entry !== "log.json") await rm(join(downloads, entry), { recursive: true, force: true });
    }
    for (const relativeCache of packCaches) {
      let cache = game;
      let present = true;
      for (const part of relativeCache.split("/")) {
        cache = join(cache, part);
        try {
          const state = await lstat(cache);
          if (!state.isDirectory() || state.isSymbolicLink() || (await realpath(cache)) !== cache) {
            throw new Error("Replay server pack cache must use real private directories.");
          }
        } catch (error) {
          if (errorCode(error) !== "ENOENT") throw error;
          present = false;
          break;
        }
      }
      if (present) await rm(cache, { recursive: true, force: true });
    }
  };
}

const addonPackCache = "config/viafabricplus/viabedrock/server_packs";
const packCaches = [addonPackCache, "config/viabedrock/server_packs"];

/** Whether a template file under the game directory is a pack cache that a replay must not inherit. */
export function isReplayPackCache(relativePath: string): boolean {
  const path = relativePath.split(sep).join("/");
  return packCaches.some((cache) => path === cache || path.startsWith(`${cache}/`));
}

/** Sums file sizes in a directory tree that must not contain symlinks. */
async function packCacheBytes(path: string): Promise<number> {
  const state = await lstat(path);
  if (state.isSymbolicLink())
    throw new Error("A kept replay pack cache must not contain symlinks.");
  if (!state.isDirectory()) return state.size;
  let bytes = 0;
  for (const entry of await readdir(path)) bytes += await packCacheBytes(join(path, entry));
  return bytes;
}

async function copyPackCache(source: string, target: string): Promise<void> {
  const bytes = await packCacheBytes(source);
  const filesystem = await statfs(resolve(target, ".."));
  requirePrivateCopySpace(bytes, filesystem.bavail * filesystem.bsize);
  await cp(source, target, { recursive: true, errorOnExist: true, force: false });
}

/**
 * Copies a kept add-on pack cache into a new replay game before launch, so the join reuses converted packs and UI
 * layers as a player's rejoin does. A missing cache leaves the game cold.
 */
export async function seedReplayPackCache(cache: string, game: string): Promise<void> {
  try {
    if (!(await lstat(cache)).isDirectory())
      throw new Error("A kept replay pack cache must be a directory.");
  } catch (error) {
    if (errorCode(error) === "ENOENT") return;
    throw error;
  }
  const target = join(game, addonPackCache);
  await mkdir(resolve(target, ".."), { recursive: true, mode: 0o700 });
  await copyPackCache(cache, target);
}

/** Replaces a kept pack cache with the one this replay's client wrote. Call only after the client stops. */
export async function keepReplayPackCache(game: string, cache: string): Promise<void> {
  const source = join(game, addonPackCache);
  try {
    await lstat(source);
  } catch (error) {
    if (errorCode(error) === "ENOENT") return;
    throw error;
  }
  const staging = `${cache}.partial`;
  await rm(staging, { recursive: true, force: true });
  await mkdir(resolve(cache, ".."), { recursive: true, mode: 0o700 });
  await copyPackCache(source, staging);
  await rm(cache, { recursive: true, force: true });
  await rename(staging, cache);
}

/** Prism may rewrite cached files, so every launcher directory has a private writable copy. */
export async function prepareReplayPrismData(
  source: string,
  target: string,
): Promise<() => Promise<void>> {
  if (
    (await realpath(source)) !== source ||
    (await realpath(target)) !== target ||
    inside(source, target) ||
    inside(target, source)
  ) {
    throw new Error("Replay Prism data must use separate real directories.");
  }
  const entries = (await readdir(source, { withFileTypes: true }))
    .toSorted((a, b) => a.name.localeCompare(b.name))
    .filter(
      (entry) =>
        !prismAccountBackup(entry.name) &&
        entry.name !== "logs" &&
        entry.name !== "instances" &&
        entry.name !== "stackanvil-desktop" &&
        !entry.name.startsWith("stackanvil-lighting-"),
    );
  let requiredBytes = 0;
  for (const entry of entries) {
    if (entry.isSymbolicLink() || (!entry.isDirectory() && !entry.isFile()))
      throw new Error("Unsupported Prism root entry.");
    requiredBytes += entry.isDirectory()
      ? await validateTree(join(source, entry.name))
      : (await lstat(join(source, entry.name))).size;
    try {
      await lstat(join(target, entry.name));
    } catch (error) {
      if (errorCode(error) === "ENOENT") continue;
      throw error;
    }
    throw new Error("Replay Prism destination already contains source data.");
  }
  const filesystem = await statfs(target);
  requirePrivateCopySpace(requiredBytes, filesystem.bavail * filesystem.bsize);
  const identity = await lstat(target);
  // Call only after the owned launcher and game have stopped. Retain configuration,
  // instance logs and evidence; dependencies can be copied again for another run.
  const release = async () => {
    const current = await lstat(target);
    if (
      current.isSymbolicLink() ||
      current.dev !== identity.dev ||
      current.ino !== identity.ino ||
      (await realpath(target)) !== target
    ) {
      throw new Error("Replay Prism directory changed; dependency cleanup refused.");
    }
    for (const name of ["assets", "libraries", "java", "cache"]) {
      if (entries.some((entry) => entry.name === name))
        await rm(join(target, name), { recursive: true, force: true });
    }
  };
  try {
    for (const entry of entries) {
      const from = join(source, entry.name);
      const to = join(target, entry.name);
      if (entry.name === "accounts.json" && entry.isFile()) {
        await copyPrismAccounts(from, to);
        continue;
      }
      await cp(from, to, {
        recursive: true,
        force: false,
        errorOnExist: true,
        verbatimSymlinks: true,
        mode: constants.COPYFILE_FICLONE,
      });
      if (entry.isFile()) await chmod(to, 0o600);
    }
  } catch (error) {
    await release();
    throw error;
  }
  return release;
}
