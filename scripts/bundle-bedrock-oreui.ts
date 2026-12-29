import { Schema, Record } from "effect";
import { decodePng, encodePng } from "./msdf-font.ts";
import { createHash } from "node:crypto";
import { lstat, readFile, readdir } from "node:fs/promises";
import { join } from "node:path";
import {
  assetZip,
  readBedrockArchive,
  ResourcePackManifestSchema,
} from "../libs/bedrock-assets/bun/index.ts";
import { applyBedrockUi } from "./bundle-bedrock-ui.ts";
import {
  oreUiFonts,
  oreUiLimit,
  verifyBuiltinOreUiContents,
  type OreUiDescriptor,
} from "../src/bedrock-oreui.ts";
import { parseJson, required, errorCode } from "../src/guards.ts";
import { print } from "../src/output.ts";
import { xzArchive } from "../libs/bedrock-assets/bun/xz.ts";

/**
 * Theme images that the data-driven form port draws. The shipped JavaScript names them; the bundle keeps the original
 * hashed files. Each name must match exactly one PNG.
 */
const oreUiFormImages = [
  "baseTextField_disabled",
  "baseTextField_default",
  "checkWhite",
  "chevron-down@0.5x.icon",
  "container_dark",
  "container_default",
  "neutral-elevated-control-panel",
  "offImage",
  "onImage",
] as const;

/** Acquire original Gameface resources; do not execute or translate the shipped JavaScript. */
export async function planBedrockOreUi(
  game: string,
  version: string,
  output: string,
  formImages: readonly string[] = oreUiFormImages,
) {
  if (!/^\d+\.\d+\.\d+\.\d+$/u.test(version))
    throw new Error("Expected a four-part Bedrock version");
  const protocol = version.split(".").slice(0, 3).join(".");
  const manifest = parseJson(
    ResourcePackManifestSchema,
    await readFile(
      join(game, "data", "resource_packs", `vanilla_${protocol}`, "manifest.json"),
      "utf8",
    ),
  );
  if (manifest.header.version.join(".") !== protocol)
    throw new Error("Bedrock resource version mismatch");
  const files = new Map<string, Uint8Array>();
  const sources: { path: string; sha256: string; entries: number }[] = [];
  let expanded = 0;
  async function read(path: string): Promise<Buffer> {
    const info = await lstat(path);
    if (!info.isFile() || info.size > 16 * 1024 * 1024)
      throw new Error("Invalid OreUI source file");
    const bytes = await readFile(path);
    sources.push({ path, sha256: createHash("sha256").update(bytes).digest("hex"), entries: 1 });
    return bytes;
  }
  function add(path: string, bytes: Uint8Array) {
    if (bytes.length === 0) return;
    expanded += bytes.length - (files.get(path)?.length ?? 0);
    if (bytes.length > 16 * 1024 * 1024 || expanded > oreUiLimit)
      throw new Error("OreUI assets exceed limits");
    files.set(path, bytes);
  }
  const hbui = join(game, "data", "gui", "dist", "hbui");
  const styles = (await readdir(hbui)).filter((name) => /^gameplay-[0-9a-f]+\.css$/u.test(name));
  const [style] = styles;
  if (style === undefined || styles.length !== 1)
    throw new Error("Expected one active OreUI gameplay stylesheet");
  const stylesheet = `hbui/${style}`;
  const css = await read(join(hbui, style));
  add(stylesheet, css);
  const fonts = oreUiFonts(css.toString("utf8"));
  const fontDirectory = join(hbui, "fonts");
  if (!(await lstat(fontDirectory)).isDirectory()) throw new Error("Invalid OreUI font directory");
  for (const name of (await readdir(fontDirectory)).toSorted()) {
    if (/\.(otf|ttf)$/u.test(name))
      add(`hbui/fonts/${name}`, await read(join(fontDirectory, name)));
  }
  const themes: string[] = [];
  for (const kind of ["menus", "gameplay"]) {
    const matches = (await readdir(hbui)).filter((name) =>
      new RegExp(`^${kind}-theme-[0-9a-f]+\\.css$`, "u").test(name),
    );
    const [theme] = matches;
    if (theme === undefined || matches.length !== 1)
      throw new Error(`Expected one active OreUI ${kind} theme stylesheet`);
    add(`hbui/${theme}`, await read(join(hbui, theme)));
    themes.push(`hbui/${theme}`);
  }
  const imageDirectory = join(hbui, "assets");
  const available = await readdir(imageDirectory);
  // Since 1.26.70 the theme references both standalone images and regions of shared atlases.
  if ((await readdir(hbui)).includes("atlas.json")) {
    const rect = Schema.Struct({
      x: Schema.Int,
      y: Schema.Int,
      width: Schema.Int,
      height: Schema.Int,
    });
    const atlas = Schema.Struct({
      name: Schema.String,
      coordinates: Schema.Record(Schema.String, rect),
    });
    const atlases = parseJson(
      Schema.Array(atlas),
      (await read(join(hbui, "atlas.json"))).toString("utf8"),
    );
    for (const { name, coordinates } of atlases) {
      if (!/^hbui\/(menus|gameplay)-atlas-[0-9a-f]+\.png$/u.test(name))
        throw new Error("Invalid OreUI atlas");
      const source = decodePng(await read(join(game, "data/gui/dist", name)));
      for (const [path, { x, y, width, height }] of Record.toEntries(coordinates)) {
        const file = path.slice("hbui/assets/".length);
        if (
          !path.startsWith("hbui/assets/") ||
          !formImages.some((image) => file.startsWith(`${image}-`))
        )
          continue;
        if (
          source.channels !== 4 ||
          x < 0 ||
          y < 0 ||
          width < 1 ||
          height < 1 ||
          x + width > source.width ||
          y + height > source.height ||
          files.has(path)
        )
          throw new Error("Invalid OreUI atlas region");
        const pixels = Buffer.alloc(width * height * 4);
        for (let row = 0; row < height; row++) {
          const start = ((y + row) * source.width + x) * 4;
          pixels.set(source.pixels.subarray(start, start + width * 4), row * width * 4);
        }
        add(path, encodePng(width, height, pixels));
        available.push(file);
      }
    }
  }
  const images = available.filter((name) => /^animation-[0-9a-f]+\.gif$/u.test(name));
  for (const image of formImages) {
    const matches = available.filter(
      (name) => name.startsWith(`${image}-`) && /^-[0-9a-f]+\.png$/u.test(name.slice(image.length)),
    );
    const [match] = matches;
    if (match === undefined || matches.length !== 1)
      throw new Error(`Expected one OreUI theme image named ${image}`);
    images.push(match);
  }
  images.sort();
  for (const name of images)
    if (!files.has(`hbui/assets/${name}`))
      add(`hbui/assets/${name}`, await read(join(imageDirectory, name)));
  const textRoot = join(game, "data", "resource_packs", "oreui");
  const archive = join(textRoot, "__brarchive", "texts.brarchive");
  const original = `${archive}.bol-orig`;
  const selected = await lstat(original)
    .then(() => original)
    .catch((error: unknown) => {
      if (errorCode(error) !== "ENOENT") throw error;
      return archive;
    });
  const texts = readBedrockArchive(await read(selected));
  required(sources.at(-1), "The OreUI text archive source").entries = texts.size;
  for (const [name, bytes] of texts) {
    if (/^[a-z]{2}_[A-Z]{2}\.lang$/u.test(name)) add(`texts/${name}`, bytes);
  }
  const textDirectory = join(textRoot, "texts");
  if (!(await lstat(textDirectory)).isDirectory()) throw new Error("Invalid OreUI text directory");
  for (const name of (await readdir(textDirectory)).toSorted()) {
    if (/^[a-z]{2}_[A-Z]{2}\.lang$/u.test(name))
      add(`texts/${name}`, await read(join(textDirectory, name)));
  }
  const descriptor: OreUiDescriptor = {
    format: 1,
    version,
    stylesheet,
    fonts,
    images: images.map((name) => `hbui/assets/${name}`),
    themes,
    languages: [...files.keys()]
      .filter((name) => name.startsWith("texts/"))
      .map((name) => name.slice(6, -5))
      .toSorted(),
  };
  add("oreui.json", Buffer.from(`${JSON.stringify(descriptor, null, 2)}\n`));
  add(
    "NOTICE.txt",
    Buffer.from(
      `Minecraft: Bedrock Edition ${version} OreUI resources.\nCopyright Mojang AB and Microsoft.\nTheme images in atlases are stored as individual PNGs. oreui.json describes the acquired resources.\n`,
    ),
  );
  const zip = assetZip(files, { store: true });
  verifyBuiltinOreUiContents(zip, version);
  // One xz stream lets matches span the language files, which share most of their keys.
  const bytes = await xzArchive(zip);
  return {
    bytes,
    preview: {
      version,
      output,
      manifest: `${output}.manifest.json`,
      sha256: createHash("sha256").update(bytes).digest("hex"),
      size: bytes.length,
      files: files.size,
      sources,
    },
  };
}

if (import.meta.main) {
  const [game, version, output, ...flags] = process.argv.slice(2);
  if (!game || !version || !output || flags.some((flag) => flag !== "--dry-run"))
    throw new Error(
      "Usage: bun scripts/bundle-bedrock-oreui.ts <game-directory> <version> <fresh-output.zip.xz> [--dry-run]",
    );
  const plan = await planBedrockOreUi(game, version, output);
  print(JSON.stringify(plan.preview));
  if (!flags.includes("--dry-run")) await applyBedrockUi(plan);
}
