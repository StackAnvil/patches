import { readFile, stat } from "node:fs/promises";
import { Record, Schema } from "effect";
import { builtinUiManifest } from "./bedrock-ui.ts";
import { isRecord } from "./guards.ts";
import { unxzArchive } from "../libs/bedrock-assets/bun/xz.ts";
import { zipEntries } from "./zip.ts";

export const builtinOreUiResource = "assets/viafabricplus-bedrock/builtin_oreui.zip.xz";
export const oreUiLimit = 64 * 1024 * 1024;

export interface OreUiFont {
  family: string;
  file: string;
  weight: number;
  style: string;
  sdf: "default" | "off";
}

export interface OreUiDescriptor {
  format: number;
  version: string;
  stylesheet: string;
  fonts: OreUiFont[];
  languages: string[];
  images?: string[];
  themes?: string[];
}

const isOreUiDescriptor = Schema.is(
  Schema.Struct({
    format: Schema.Finite,
    version: Schema.String,
    stylesheet: Schema.String,
    fonts: Schema.Array(
      Schema.Struct({
        family: Schema.String,
        file: Schema.String,
        weight: Schema.Finite,
        style: Schema.String,
        sdf: Schema.Literals(["default", "off"]),
      }),
    ),
    languages: Schema.Array(Schema.String),
    images: Schema.String.pipe(Schema.Array, Schema.optionalKey),
    themes: Schema.String.pipe(Schema.Array, Schema.optionalKey),
  }),
);

/** Read the declarations used by the acquired gameplay stylesheet, including Gameface's SDF opt-out. */
export function oreUiFonts(css: string): OreUiFont[] {
  const fonts: OreUiFont[] = [];
  for (const match of css.matchAll(/@font-face\{([^}]+)\}/gu)) {
    const properties = new Map(
      (match[1] ?? "").split(";").map((property) => {
        const colon = property.indexOf(":");
        return [property.slice(0, colon).trim(), property.slice(colon + 1).trim()];
      }),
    );
    const family = properties.get("font-family"),
      url = /^url\(ui:\/\/hbui\/(fonts\/[^/()]+\.(?:otf|ttf))\)$/u.exec(
        properties.get("src") ?? "",
      );
    if (!family || !url) throw new Error("Unsupported OreUI font-face declaration");
    const sdf = properties.get("coh-font-sdf");
    if (sdf !== undefined && sdf !== "off")
      throw new Error("Unsupported OreUI font SDF declaration");
    fonts.push({
      family,
      file: `hbui/${url[1]}`,
      weight: Number(properties.get("font-weight") ?? 400),
      style: properties.get("font-style") ?? "normal",
      sdf: sdf ?? "default",
    });
  }
  return fonts;
}

/** Animation GIFs and theme PNGs, at most 2048 pixels on each side. */
function validOreUiImage(path: string, image: Buffer): boolean {
  let height: number, width: number;
  if (path.endsWith(".png")) {
    if (
      image.length < 24 ||
      !image.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])) ||
      image.subarray(12, 16).toString("ascii") !== "IHDR"
    )
      return false;
    width = image.readUInt32BE(16);
    height = image.readUInt32BE(20);
  } else {
    if (image.length < 13 || !["GIF87a", "GIF89a"].includes(image.subarray(0, 6).toString("ascii")))
      return false;
    width = image.readUInt16LE(6);
    height = image.readUInt16LE(8);
  }
  return width > 0 && height > 0 && width <= 2048 && height <= 2048;
}

/**
 * Keep OreUI faces separate from the classic JSON UI font registrations and display transform.
 * `bytes` is the stored ZIP inside the bundled xz stream.
 */
export function verifyBuiltinOreUiContents(bytes: Buffer, version: string): void {
  const entries = zipEntries(bytes);
  if (entries.size > 256) throw new Error("Bundled OreUI exceeds the file count limit");
  let expanded = 0;
  for (const [path, read] of entries) {
    if (
      /[\\:\0]/u.test(path) ||
      path.split("/").includes("..") ||
      !/^(?:oreui\.json|NOTICE\.txt|hbui\/gameplay-[0-9a-f]+\.css|hbui\/(?:menus|gameplay)-theme-[0-9a-f]+\.css|hbui\/fonts\/[^/]+\.(?:otf|ttf)|hbui\/assets\/animation-[0-9a-f]+\.gif|hbui\/assets\/[A-Za-z0-9_.@-]+-[0-9a-f]+\.png|texts\/[a-z]{2}_[A-Z]{2}\.lang)$/u.test(
        path,
      )
    )
      throw new Error(`Invalid bundled OreUI path: ${path}`);
    const contents = read();
    expanded += contents.length;
    if (contents.length === 0 || contents.length > 16 * 1024 * 1024 || expanded > oreUiLimit)
      throw new Error("Bundled OreUI exceeds asset limits");
    if (
      /\.(otf|ttf)$/u.test(path) &&
      (contents.length < 12 || ![0x4f_54_54_4f, 0x00_01_00_00].includes(contents.readUInt32BE(0)))
    )
      throw new Error(`Invalid bundled OreUI font: ${path}`);
  }
  const images = [...entries.keys()].filter((path) => path.startsWith("hbui/assets/")).toSorted();
  for (const path of images) {
    const image = entries.get(path)?.();
    if (!image || !validOreUiImage(path, image)) throw new Error("Invalid bundled OreUI image");
  }
  const parsed: unknown = JSON.parse(entries.get("oreui.json")?.().toString("utf8") ?? "null");
  const descriptor = isOreUiDescriptor(parsed) ? parsed : undefined;
  if (
    descriptor?.format !== 1 ||
    descriptor.version !== version ||
    !/^hbui\/gameplay-[0-9a-f]+\.css$/u.test(descriptor.stylesheet) ||
    !entries.has(descriptor.stylesheet) ||
    !entries.has("NOTICE.txt") ||
    descriptor.fonts.length === 0 ||
    descriptor.fonts.length > 32 ||
    !descriptor.languages.includes("en_US") ||
    new Set(descriptor.languages).size !== descriptor.languages.length
  )
    throw new Error("Invalid bundled OreUI descriptor");
  const stylesheet = entries.get(descriptor.stylesheet)?.();
  if (!stylesheet) throw new Error("Bundled OreUI stylesheet is missing");
  if (JSON.stringify(descriptor.fonts) !== JSON.stringify(oreUiFonts(stylesheet.toString("utf8"))))
    throw new Error("Bundled OreUI font registrations do not match the stylesheet");
  if (JSON.stringify(descriptor.images ?? []) !== JSON.stringify(images))
    throw new Error("Bundled OreUI images do not match the descriptor");
  const themes = [...entries.keys()]
    .filter((path) => /^hbui\/(?:menus|gameplay)-theme-/u.test(path))
    .toSorted(
      (a, b) => Number(a.includes("/gameplay-theme")) - Number(b.includes("/gameplay-theme")),
    );
  if (JSON.stringify(descriptor.themes ?? []) !== JSON.stringify(themes))
    throw new Error("Bundled OreUI themes do not match the descriptor");
  for (const font of descriptor.fonts) {
    if (
      typeof font.family !== "string" ||
      font.family.length === 0 ||
      font.family.length > 128 ||
      !/^hbui\/fonts\/[^/]+\.(otf|ttf)$/u.test(font.file) ||
      !entries.has(font.file) ||
      ![400, 700].includes(font.weight) ||
      !["normal", "italic"].includes(font.style) ||
      !["default", "off"].includes(font.sdf)
    )
      throw new Error("Invalid bundled OreUI font registration");
  }
  for (const language of descriptor.languages) {
    if (!/^[a-z]{2}_[A-Z]{2}$/u.test(language) || !entries.has(`texts/${language}.lang`))
      throw new Error("Missing bundled OreUI language");
  }
  const languages = [...entries.keys()]
    .filter((path) => path.startsWith("texts/"))
    .map((path) => path.slice(6, -5))
    .toSorted();
  if (JSON.stringify(descriptor.languages) !== JSON.stringify(languages))
    throw new Error("Bundled OreUI languages do not match the descriptor");
}

export async function verifyBuiltinOreUi(path: string, version: string): Promise<string> {
  if ((await stat(path)).size > oreUiLimit) throw new Error("Bundled OreUI exceeds the size limit");
  const declared: unknown = JSON.parse(await readFile(`${path}.manifest.json`, "utf8"));
  const bytes = await readFile(path);
  const actual = builtinUiManifest(version, bytes);
  if (
    !isRecord(declared) ||
    Record.toEntries(actual).some(([key, value]) => declared[key] !== value)
  )
    throw new Error("Bundled OreUI identity mismatch");
  // The stored ZIP adds a few headers to at most `oreUiLimit` bytes of files.
  verifyBuiltinOreUiContents(await unxzArchive(bytes, oreUiLimit + 1024 * 1024), version);
  return path;
}

/** The addon is the renderer on both direct and ViaProxy connections. */
export async function verifyEmbeddedBuiltinOreUi(
  artifact: string,
  bundle: string,
  version: string,
): Promise<void> {
  await verifyBuiltinOreUi(bundle, version);
  const embedded = zipEntries(await readFile(artifact));
  for (const suffix of ["", ".manifest.json"]) {
    if (
      !embedded
        .get(`${builtinOreUiResource}${suffix}`)?.()
        .equals(await readFile(`${bundle}${suffix}`))
    )
      throw new Error("The Bedrock add-on did not embed the verified OreUI bundle and manifest");
  }
}
