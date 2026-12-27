import { expect, test } from "bun:test";
import { releaseNotes, releasePatchList, type ReleaseNotesInput } from "../src/release-notes.ts";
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

function example(): ReleaseNotesInput {
  return {
    tag: "stack-v0.6.9",
    minecraft: "26.3",
    bedrock: "1.26.60",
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
}

test("release notes lead with player downloads and fold developer libraries away", () => {
  const text = releaseNotes(example());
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

test("developer links identify the checked-out source and publishing run", () => {
  const input = example();
  const commit = "a".repeat(40);
  const generated = releaseNotes({ ...input, source: { repository: "StackAnvil/patches", commit, runId: "123" } });
  expect(generated).toContain(`https://github.com/StackAnvil/patches/commit/${commit}`);
  expect(generated).toContain("https://github.com/StackAnvil/patches/actions/runs/123");
  expect(releaseNotes(input)).not.toContain("/actions/runs/");
});

test("each project patch list folds into a counted details block", () => {
  const text = releasePatchList(example());
  expect(text).toContain("<summary><strong>ViaBedrock</strong> · 3 patches</summary>");
  expect(text).toContain("#### Build setup");
  expect(text).toContain("- [fix(maps): restore map rendering](https://example.test/maps.patch)");
  expect(text).not.toContain("Upstreamable");
  expect(text).not.toContain("unpatched");
  for (const details of text.split("<details>").slice(1)) {
    expect(details).toContain("</details>");
  }
});

test("match the client, server line and pinned loader with their downloads", () => {
  const text = releaseNotes(example());
  const links = files.filter((file) =>
    text.includes(
      `[\`${file}\`](https://github.com/StackAnvil/patches/releases/download/stack-v0.6.9/${file})`,
    ),
  );
  expect(links).toEqual(files);
  expect(text).toContain("Java Edition 26.3");
  expect(text).toContain("Bedrock 1.26.60");
  expect(text).toContain("Fabric Loader 0.19.5");
  expect(text).toContain("ViaFabricPlus 5.1.4-SNAPSHOT, build #2296");
  expect(text).not.toContain("Compare with");
  expect(text).not.toContain("example.test/maps.patch");
  expect(text).toContain(
    "[All 3 patches and upstream revisions](https://github.com/StackAnvil/patches/releases/download/stack-v0.6.9/patches.md)",
  );
});

test("count patch files per stack and keep renamed paths visible", () => {
  const comparison = {
    tag: "stack-v0.6.8",
    url: "https://example.test/comparison",
    diff: [
      "M",
      "patches/viabedrock/upstreamable/a.patch",
      "A",
      "patches/viabedrock/deferred/b.patch",
      "D",
      "patches/viabedrock/upstreamable/b.patch",
      "A",
      "patches/viabedrock/upstreamable/one more.patch",
      "D",
      "patches/viaproxy/upstreamable/c.patch",
      "",
    ].join("\0"),
  };
  const notes = releaseNotes({ ...example(), comparison });
  expect(notes).toContain("[Compare with stack-v0.6.8](https://example.test/comparison)");
  expect(notes).toContain("| ViaBedrock | 2 | 1 | 1 |");
  expect(notes).toContain("| ViaProxy | 0 | 0 | 1 |");
  const unchanged = releaseNotes({ ...example(), comparison: { ...comparison, diff: "" } });
  expect(unchanged).toContain("No patch files changed.");
});

test("keep every patch and its reason in the full inventory when the changelog is large", () => {
  const context = example();
  const projects = [
    {
      id: "viaproxy",
      upstream: "example/upstream",
      baseSha: "42".repeat(20),
      groups: [
        {
          title: "Deferred",
          patches: Array.from({ length: 500 }, (_, index) => ({
            title: `Patch ${index}`,
            url: `https://example.test/${index}.patch`,
            reason: "Waiting for the protocol definition.",
          })),
        },
      ],
    },
  ];
  const body = releaseNotes({ ...context, projects });
  expect(body).toContain("[All 500 patches");
  expect(body.length).toBeLessThan(5000);
  const patches = releasePatchList({ ...context, projects });
  expect(patches).toContain("[Patch 499](https://example.test/499.patch)");
  expect(patches).toContain("Waiting for the protocol definition.");
  expect(patches).toContain("https://github.com/example/upstream/commit/" + "42".repeat(20));
});
