import { addonPattern, proxyPattern, modpackPattern } from "../../../src/artifact-names.ts";
import { site } from "./site";

interface ReleaseAsset {
  name: string;
  url: string;
  size: number;
}

export interface Release {
  tag: string;
  url: string;
  publishedAt: string;
  assets: ReleaseAsset[];
  minecraft?: string;
}

export type Setup = "proxy" | "fabric";

function parsedUrl(value: unknown): URL | null {
  if (typeof value !== "string") return null;
  try {
    return new URL(value);
  } catch {
    return null;
  }
}

function githubUrl(value: unknown, prefix: string) {
  const url = parsedUrl(value);
  return url?.origin === "https://github.com" &&
    url.pathname.startsWith(prefix) &&
    !url.username &&
    !url.password
    ? url.href
    : undefined;
}

export function parseRelease(value: unknown): Release | null {
  if (!value || typeof value !== "object") return null;
  if (
    !("tag_name" in value) ||
    typeof value.tag_name !== "string" ||
    !("html_url" in value) ||
    !("assets" in value) ||
    !Array.isArray(value.assets) ||
    ("draft" in value && value.draft) ||
    ("prerelease" in value && value.prerelease)
  )
    return null;
  const url = githubUrl(value.html_url, "/StackAnvil/patches/releases/tag/");
  if (!url) return null;
  const tag = value.tag_name;
  const assets = value.assets.flatMap((asset: unknown): ReleaseAsset[] => {
    if (!asset || typeof asset !== "object") return [];
    if (
      !("name" in asset) ||
      typeof asset.name !== "string" ||
      !("browser_download_url" in asset) ||
      !("size" in asset) ||
      typeof asset.size !== "number" ||
      asset.size < 0 ||
      ("state" in asset && asset.state !== "uploaded")
    )
      return [];
    const download = githubUrl(
      asset.browser_download_url,
      "/StackAnvil/patches/releases/download/",
    );
    if (!download) return [];
    // A release snapshot must never combine assets from different release tags.
    const expected = `/StackAnvil/patches/releases/download/${encodeURIComponent(tag)}/`;
    if (!new URL(download).pathname.startsWith(expected)) return [];
    return [{ name: asset.name, url: download, size: asset.size }];
  });
  // Two packs make the target ambiguous, so the page names no version rather than a guessed one.
  const modpack = only(assets, modpackPattern);
  const minecraft = modpack ? modpackPattern.exec(modpack.name)?.[1] : undefined;
  const publishedAt =
    "published_at" in value && typeof value.published_at === "string" ? value.published_at : "";
  return {
    tag: value.tag_name,
    url,
    // The page formats this date during rendering, where an invalid date throws.
    publishedAt: Number.isNaN(Date.parse(publishedAt)) ? "" : publishedAt,
    assets,
    ...(minecraft ? { minecraft } : {}),
  };
}

function only(assets: ReleaseAsset[], pattern: RegExp) {
  const matches = assets.filter((asset) => pattern.test(asset.name));
  return matches.length === 1 ? matches[0] : undefined;
}

interface DownloadOption {
  label: string;
  hint: string;
  files: { title: string; asset: ReleaseAsset }[];
}

/** The ways to get a setup's files. The page offers each option it can fill from one release. */
export function setupDownloads(release: Release | null, setup: Setup): DownloadOption[] {
  const assets = release?.assets ?? [];
  if (setup === "proxy") {
    const proxy = only(assets, proxyPattern);
    return proxy
      ? [
          {
            label: "Download ViaProxy",
            hint: "Run it in its own folder beside your Java client.",
            files: [{ title: "ViaProxy", asset: proxy }],
          },
        ]
      : [];
  }
  const viafabricplus = only(
    assets,
    /^ViaFabricPlus-(?!.*(?:-sources|-javadoc|-api)\.jar$).+\.jar$/u,
  );
  const addon = only(assets, addonPattern);
  const modpack = only(assets, modpackPattern);
  return [
    ...(viafabricplus && addon
      ? [
          {
            label: "Download both mods",
            hint: "Put them in your Fabric mods folder. Keep only one ViaFabricPlus JAR there.",
            files: [
              { title: "ViaFabricPlus", asset: viafabricplus },
              { title: "Bedrock add-on", asset: addon },
            ],
          },
        ]
      : []),
    ...(modpack
      ? [
          {
            label: "Download the modpack",
            hint: "It has both mods. Import it into Modrinth App, Prism Launcher, or ATLauncher.",
            files: [{ title: "Client modpack", asset: modpack }],
          },
        ]
      : []),
  ];
}

export function releaseLink(release: Release | null) {
  return release?.url ?? site.latestRelease;
}
