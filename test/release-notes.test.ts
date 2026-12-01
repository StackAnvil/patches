import { expect, test } from "bun:test";
import { releaseNotes, type ReleaseNotesInput } from "../src/release-notes.ts";
import { releaseDownloads } from "../src/release-downloads.ts";

const files = [
  "StackAnvil-26.3.mrpack",
  "viafabricplus-bedrock-1.2.1-StackAnvil.jar",
  "ViaFabricPlus-5.1.4-SNAPSHOT.jar",
  "ViaProxy-3.5.0-StackAnvil.jar",
  "ViaBedrock-0.0.32-StackAnvil.jar",
  "cubeconverter-1.3-StackAnvil.jar",
  "stackanvil-foundry-companion-0.1.0.jar",
];

function notes(): string {
  const input: ReleaseNotesInput = {
    tag: "stack-v0.6.9",
    minecraft: "26.3",
    loader: "0.19.5",
    downloads: releaseDownloads("StackAnvil/patches", "stack-v0.6.9", files),
    viaFabricPlus: {
      build: 2296,
      commit: "a1ca6882cecd08d40d9e530a793fccd9b4796937",
      version: "5.1.4-SNAPSHOT",
    },
    projects: [
      {
        id: "viabedrock",
        upstream: "ViaVersionAddons/ViaBedrock",
        baseSha: "99f810ede0b2a6c2b0419c91cb5d55a7422f4d29",
        groups: [
          {
            title: "Build setup",
            patches: [
              {
                title: "chore(build): configure StackAnvil identity",
                url: "https://example.test/setup.patch",
              },
            ],
          },
          {
            title: "Upstream changes",
            patches: [
              { title: "fix(maps): restore map rendering", url: "https://example.test/maps.patch" },
              {
                title: "fix(sound): decode sound packets",
                url: "https://example.test/sound.patch",
              },
            ],
          },
          { title: "Covered by another upstream PR", patches: [] },
        ],
      },
      {
        id: "unpatched",
        upstream: "example/unpatched",
        baseSha: "0000000000000000000000000000000000000000",
        groups: [{ title: "Build setup", patches: [] }],
      },
    ],
  };
  return releaseNotes(input);
}

test("release notes lead with player downloads and fold developer libraries away", () => {
  const text = notes();
  expect(text.startsWith("# StackAnvil 0.6.9\n")).toBe(true);
  expect(text).toContain("## Fabric mods");
  expect(text.indexOf("## Client modpack")).toBeLessThan(text.indexOf("## ViaProxy"));
  expect(text.indexOf("## ViaProxy")).toBeLessThan(text.indexOf("## What changed"));

  const libraries = text.indexOf("Libraries for developers");
  expect(libraries).toBeGreaterThan(0);
  expect(text.indexOf("ViaBedrock-0.0.32-StackAnvil.jar")).toBeGreaterThan(libraries);
  expect(text.indexOf("cubeconverter-1.3-StackAnvil.jar")).toBeGreaterThan(libraries);
  expect(text.slice(0, libraries)).not.toContain("ViaBedrock-0.0.32-StackAnvil.jar");
});

test("each project patch list folds into a counted details block", () => {
  const text = notes();
  expect(text).toContain("<summary><strong>ViaBedrock</strong> · 3 patches</summary>");
  expect(text).toContain("#### Build setup");
  expect(text).toContain("- [fix(maps): restore map rendering](https://example.test/maps.patch)");
  expect(text).not.toContain("Upstreamable");
  expect(text).not.toContain("unpatched");
  for (const details of text.split("<details>").slice(1)) {
    expect(details).toContain("</details>");
  }
});
