import { expect, test } from "bun:test";
import { formatSize } from "../site/src/lib/setups";
import { parseRelease, releaseLink, setupDownloads } from "../site/src/lib/releases";

const tag = "stack-v1.2.3";
function asset(name: string, release = tag) {
  return {
    name,
    browser_download_url: `https://github.com/StackAnvil/patches/releases/download/${release}/${name}`,
    size: 1024,
    state: "uploaded",
  };
}
function release(assets: ReturnType<typeof asset>[]) {
  return {
    tag_name: tag,
    html_url: `https://github.com/StackAnvil/patches/releases/tag/${tag}`,
    published_at: "2026-11-14T12:00:00Z",
    assets,
  };
}

function fileNames(options: ReturnType<typeof setupDownloads>) {
  return options.map(({ files }) => files.map(({ asset }) => asset.name));
}

test("Fabric offers the tested pair from one release or the modpack", () => {
  const parsed = parseRelease(
    release([
      asset("ViaFabricPlus-5.1.4-SNAPSHOT.jar"),
      asset("ViaFabricPlus-5.1.4-SNAPSHOT-api.jar"),
      asset("viafabricplus-bedrock-1.0-StackAnvil.1.0.0.jar"),
      asset("ViaProxy-3.4-StackAnvil.1.0.0.jar"),
      asset("StackAnvil-26.3-v1.0.0.mrpack"),
    ]),
  );
  expect(fileNames(setupDownloads(parsed, "fabric"))).toEqual([
    ["ViaFabricPlus-5.1.4-SNAPSHOT.jar", "viafabricplus-bedrock-1.0-StackAnvil.1.0.0.jar"],
    ["StackAnvil-26.3-v1.0.0.mrpack"],
  ]);
  expect(fileNames(setupDownloads(parsed, "proxy"))).toEqual([["ViaProxy-3.4-StackAnvil.1.0.0.jar"]]);
  expect(parsed?.minecraft).toBe("26.3");
});

test("an incomplete or ambiguous Fabric pair leaves only the modpack or the release assets", () => {
  const incomplete = parseRelease(release([asset("ViaFabricPlus-5.1.4.jar")]));
  expect(setupDownloads(incomplete, "fabric")).toEqual([]);
  const packOnly = parseRelease(
    release([asset("ViaFabricPlus-5.1.4.jar"), asset("StackAnvil-26.3.mrpack")]),
  );
  expect(fileNames(setupDownloads(packOnly, "fabric"))).toEqual([["StackAnvil-26.3.mrpack"]]);
  expect(releaseLink(incomplete)).toBe(`https://github.com/StackAnvil/patches/releases/tag/${tag}`);
  const ambiguous = parseRelease(
    release([
      asset("ViaFabricPlus-5.1.3.jar"),
      asset("ViaFabricPlus-5.1.4.jar"),
      asset("viafabricplus-bedrock-1.0-StackAnvil.jar"),
    ]),
  );
  expect(setupDownloads(ambiguous, "fabric")).toEqual([]);
});

test("foreign assets and assets from another tag cannot enter the download pair", () => {
  const parsed = parseRelease(
    release([
      asset("ViaFabricPlus-5.1.4.jar"),
      asset("viafabricplus-bedrock-1.0-StackAnvil.jar", "stack-v0.9.0"),
      {
        ...asset("viafabricplus-bedrock-2.0-StackAnvil.jar"),
        browser_download_url: "https://example.com/untrusted.jar",
      },
    ]),
  );
  expect(setupDownloads(parsed, "fabric")).toEqual([]);
  expect(parsed?.assets).toHaveLength(1);
});

test("missing or unpublished release metadata leaves a usable GitHub fallback", () => {
  expect(parseRelease(null)).toBeNull();
  expect(parseRelease({ ...release([]), draft: true })).toBeNull();
  expect(parseRelease({ ...release([]), prerelease: true })).toBeNull();
  expect(parseRelease({ ...release([]), html_url: "https://example.com/release" })).toBeNull();
  expect(setupDownloads(null, "proxy")).toEqual([]);
  expect(releaseLink(null)).toBe("https://github.com/StackAnvil/patches/releases/latest");
});

test("two modpacks or an invalid publish date leave the page without guessed details", () => {
  const parsed = parseRelease({
    ...release([asset("StackAnvil-26.3.mrpack"), asset("StackAnvil-26.4.mrpack")]),
    published_at: "not a date",
  });
  expect(parsed?.minecraft).toBeUndefined();
  expect(setupDownloads(parsed, "fabric")).toEqual([]);
  expect(parsed?.publishedAt).toBe("");
  expect(parseRelease(release([]))?.publishedAt).toBe("2026-11-14T12:00:00Z");
});

test("download sizes match the sizes GitHub shows on the release page", () => {
  expect(formatSize(276_597_887)).toBe("264 MB");
  expect(formatSize(100_904_168)).toBe("96.2 MB");
  expect(formatSize(10_370_000)).toBe("9.89 MB");
  expect(formatSize(72_294)).toBe("70.6 KB");
});
