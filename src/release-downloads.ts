import { addonPattern, proxyPattern, modpackPattern, stackJarSuffix } from "./artifact-names.ts";

export type ReleaseDownloadId =
  | "modpack"
  | "addon"
  | "viafabricplus"
  | "companion"
  | "viaproxy"
  | "viabedrock"
  | "cubeconverter";

export interface ReleaseDownload {
  id: ReleaseDownloadId;
  title: string;
  file: string;
  url: string;
}

interface DownloadPattern {
  readonly id: ReleaseDownloadId;
  readonly title: string;
  readonly pattern: RegExp;
}

const downloadPatterns: readonly DownloadPattern[] = [
  { id: "modpack", title: "Bedrock client modpack", pattern: modpackPattern },
  {
    id: "addon",
    title: "Bedrock add-on",
    pattern: addonPattern,
  },
  { id: "viafabricplus", title: "ViaFabricPlus", pattern: /^ViaFabricPlus-.+\.jar$/u },
  {
    id: "companion",
    title: "Foundry companion",
    pattern: /^stackanvil-foundry-companion-.+\.jar$/u,
  },
  {
    id: "viaproxy",
    title: "ViaProxy",
    pattern: proxyPattern,
  },
  {
    id: "viabedrock",
    title: "ViaBedrock",
    pattern: new RegExp(`^ViaBedrock-.+${stackJarSuffix.source}`, "u"),
  },
  {
    id: "cubeconverter",
    title: "CubeConverter",
    pattern: new RegExp(`^cubeconverter-.+${stackJarSuffix.source}`, "u"),
  },
];

export function releaseDownloads(
  repository: string,
  tag: string,
  files: readonly string[],
): Record<ReleaseDownloadId, ReleaseDownload> {
  if (!tag) throw new Error("A release tag is required for download links");
  const selected = new Map<ReleaseDownloadId, ReleaseDownload>();
  for (const { id, title, pattern } of downloadPatterns) {
    const matches = files.filter((file) => pattern.test(file));
    const [match] = matches;
    if (match === undefined || matches.length !== 1)
      throw new Error(`Expected one ${title} download, found ${matches.length}`);
    selected.set(id, {
      id,
      title,
      file: match,
      url: `https://github.com/${repository}/releases/download/${encodeURIComponent(tag)}/${encodeURIComponent(match)}`,
    });
  }
  const download = (id: ReleaseDownloadId): ReleaseDownload => {
    const found = selected.get(id);
    if (found === undefined) throw new Error(`Missing ${id} download`);
    return found;
  };
  return {
    modpack: download("modpack"),
    addon: download("addon"),
    viafabricplus: download("viafabricplus"),
    companion: download("companion"),
    viaproxy: download("viaproxy"),
    viabedrock: download("viabedrock"),
    cubeconverter: download("cubeconverter"),
  };
}

/** A download link labeled with the asset name, so it matches the release asset list. */
export function fileLink({ file, url }: ReleaseDownload): string {
  return `[\`${file}\`](${url})`;
}
