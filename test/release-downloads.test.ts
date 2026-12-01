import { expect, test } from "bun:test";
import { fileLink, releaseDownloads } from "../src/release-downloads.ts";

const files = [
  "StackAnvil-26.3.mrpack",
  "viafabricplus-bedrock-1.1.1-StackAnvil.jar",
  "ViaFabricPlus-5.1.2-SNAPSHOT.jar",
  "ViaProxy-3.4.15-StackAnvil.jar",
  "ViaBedrock-0.0.31-StackAnvil.jar",
  "cubeconverter-1.3-StackAnvil.jar",
  "stackanvil-foundry-companion-0.1.0.jar",
];

test("download links select each published artifact and preserve tag and filename encoding", () => {
  const tag = "stack-v0.3.6+preview";
  const released = [
    ...files,
    "viafabricplus-manifest.json",
    "viafabricplus-bedrock-manifest.json",
    "StackAnvil-26.3-Prism-Launcher_Config.zip",
  ];
  const downloads = Object.values(releaseDownloads("StackAnvil/patches", tag, released.reverse()));
  expect(downloads.map(({ file }) => file).sort()).toEqual([...files].sort());
  for (const download of downloads) {
    const url = new URL(download.url);
    expect(url.origin).toBe("https://github.com");
    expect(decodeURIComponent(url.pathname.split("/").at(-2)!)).toBe(tag);
    expect(decodeURIComponent(url.pathname.split("/").at(-1)!)).toBe(download.file);
  }
  expect(releaseDownloads("StackAnvil/patches", tag, files).addon.file).toBe(
    "viafabricplus-bedrock-1.1.1-StackAnvil.jar",
  );
});

test("missing or ambiguous artifacts cannot produce published download links", () => {
  for (const file of files) {
    expect(() =>
      releaseDownloads(
        "StackAnvil/patches",
        "stack-v0.3.6",
        files.filter((other) => other !== file),
      ),
    ).toThrow();
    expect(() =>
      releaseDownloads("StackAnvil/patches", "stack-v0.3.6", [...files, file]),
    ).toThrow();
  }
  expect(() => releaseDownloads("StackAnvil/patches", "", files)).toThrow();
});

test("download links show the asset name that players see in the release", () => {
  const { modpack } = releaseDownloads("StackAnvil/patches", "stack-v0.6.9", files);
  expect(fileLink(modpack)).toBe(
    "[`StackAnvil-26.3.mrpack`](https://github.com/StackAnvil/patches/releases/download/stack-v0.6.9/StackAnvil-26.3.mrpack)",
  );
});
