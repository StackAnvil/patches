import { execFileSync } from "node:child_process";
import { readFile, readdir, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Effect } from "effect";
import { pinnedBedrockRelease } from "./bedrock-release.ts";
import { getSeries, getTarget, root, targetIds } from "./model.ts";
import { modpackTarget } from "./modpack.ts";
import { parsePatchMessage } from "./patch-message.ts";
import { git } from "./process.ts";
import {
  fileLink,
  releaseDownloads,
  type ReleaseDownload,
  type ReleaseDownloadId,
} from "./release-downloads.ts";
import { readViaFabricPlusPin } from "./viafabricplus.ts";

export interface ReleaseNotePatch {
  title: string;
  url: string;
  reason?: string | undefined;
}

export interface ReleaseNoteGroup {
  title: string;
  patches: readonly ReleaseNotePatch[];
}

export interface ReleaseNoteProject {
  id: string;
  upstream: string;
  baseSha: string;
  groups: readonly ReleaseNoteGroup[];
}

export interface ReleaseNotesInput {
  tag: string;
  minecraft: string;
  bedrock: string;
  source?: { repository: string; commit: string; runId?: string | undefined };
  comparison?: { tag: string; url: string; diff: string } | undefined;
  loader: string;
  downloads: Record<ReleaseDownloadId, ReleaseDownload>;
  viaFabricPlus: { build: number; commit: string; version: string };
  projects: readonly ReleaseNoteProject[];
}

const projectTitles: Record<string, string> = {
  cubeconverter: "CubeConverter",
  viabedrock: "ViaBedrock",
  "viafabricplus-bedrock": "Bedrock add-on",
  viaproxy: "ViaProxy",
};

const groupTitles = {
  setup: "Build setup",
  upstreamable: "Upstream changes",
  deferred: "Covered by another upstream PR",
  downstream: "StackAnvil policy",
} as const;

function patchCount(project: ReleaseNoteProject): number {
  return project.groups.reduce((total, group) => total + group.patches.length, 0);
}

/** Keep the full patch history accessible without duplicating it in each store's changelog. */
export function releasePatchList({
  tag,
  projects,
}: Pick<ReleaseNotesInput, "tag" | "projects">): string {
  const lines = [
    `# StackAnvil ${tag} patches`,
    "",
    "Each link opens the patch and its commit message at the release revision.",
    "",
  ];
  for (const project of projects) {
    const count = patchCount(project);
    if (count === 0) continue;
    lines.push(
      "<details>",
      `<summary><strong>${projectTitles[project.id] ?? project.id}</strong> · ${count} ${count === 1 ? "patch" : "patches"}</summary>`,
      "",
      `Based on [\`${project.baseSha.slice(0, 12)}\`](https://github.com/${project.upstream}/commit/${project.baseSha})`,
      "",
    );
    for (const group of project.groups) {
      if (group.patches.length === 0) continue;
      lines.push(`#### ${group.title}`, "");
      for (const patch of group.patches) {
        lines.push(`- [${patch.title}](${patch.url})`);
        if (patch.reason !== undefined) lines.push(`  - ${patch.reason}`);
      }
      lines.push("");
    }
    lines.push("</details>", "");
  }

  return `${lines.join("\n")}\n`;
}

function changes(comparison: ReleaseNotesInput["comparison"]): string[] {
  if (!comparison) return [];
  const counts = new Map<string, { A: number; D: number; M: number }>();
  const entries = comparison.diff.split("\0");
  for (let i = 0; i < entries.length - 1; i += 2) {
    const status = entries[i];
    const project = entries[i + 1]?.split("/")[1];
    if (!project || (status !== "A" && status !== "D" && status !== "M"))
      throw new Error("Invalid patch file comparison");
    const count = counts.get(project) ?? { A: 0, D: 0, M: 0 };
    count[status]++;
    counts.set(project, count);
  }
  const lines = [
    `[Compare with ${comparison.tag}](${comparison.url}). These counts track patch files, including rebases. A move counts as one removal and one addition.`,
    "",
  ];
  if (counts.size === 0) return [...lines, "No patch files changed.", ""];
  lines.push("| Stack | Added | Edited | Removed |", "| --- | ---: | ---: | ---: |");
  for (const [project, count] of counts) {
    lines.push(`| ${projectTitles[project] ?? project} | ${count.A} | ${count.M} | ${count.D} |`);
  }
  return [...lines, ""];
}

/** Players can choose a release artifact before opening any developer references. */
export function releaseNotes({
  tag,
  minecraft,
  loader,
  bedrock,
  downloads,
  viaFabricPlus,
  projects,
  source,
  comparison,
}: ReleaseNotesInput): string {
  const asset = (file: string) => new URL(file, downloads.modpack.url).href;
  const count = projects.reduce((total, project) => total + patchCount(project), 0);
  const lines = [
    `# StackAnvil ${tag.replace(/^stack-v/u, "")}`,
    "",
    `Use **Java Edition ${minecraft}** with a **Bedrock ${bedrock}** server. Choose one setup.`,
    "",
    "## Fabric mods",
    "",
    `**Recommended for Friends, Realms and LAN.** Install Fabric Loader ${loader}. Put both files in the client's \`mods\` folder.`,
    "",
    `- ${fileLink(downloads.addon)} includes ViaBedrock and CubeConverter.`,
    `- ${fileLink(downloads.viafabricplus)} is ViaFabricPlus ${viaFabricPlus.version}, build #${viaFabricPlus.build}. Keep a single copy.`,
    "",
    "In **Multiplayer**, add your server and select Bedrock in ViaFabricPlus. You can also get the add-on on [CurseForge](https://www.curseforge.com/minecraft/mc-mods/stackanvil-bedrock-addon-for-viafabricplus).",
    "",
    "## Client modpack",
    "",
    `Import ${fileLink(downloads.modpack)} into Modrinth App, Prism Launcher or ATLauncher. It includes Fabric, both mods and the Foundry companion. Launch the instance, sign in and add your server in **Multiplayer**. Select Bedrock in ViaFabricPlus.`,
    "",
    "## ViaProxy",
    "",
    `To use an unmodified Java client, run ${fileLink(downloads.viaproxy)} in its own folder. Enter the server address, choose Bedrock ${bedrock} and select **Start**. Join the address ViaProxy shows. Friends, Realms and LAN menus require the Fabric mods.`,
    "",
    "## What changed",
    "",
    ...changes(comparison),
    `[All ${count} patches and upstream revisions](${asset("patches.md")}) · [Checks and known gaps](${asset("validation.md")}) · [Validation data](${asset("validation.json")})`,
    "",
    "These builds are experimental. Test your setup before using it on a production server.",
    "",
    "<details>",
    "<summary><strong>Bedrock Foundry companion</strong></summary>",
    "",
    `To launch a local [Bedrock Foundry](https://github.com/StackAnvil/BedrockFoundry) server from the ViaFabricPlus server list, install ${fileLink(downloads.companion)} beside the add-on and select **Open Foundry**. The companion includes Foundry for x86-64 Windows and Linux. It starts the server when you join and stops it when you quit the game.`,
    "",
    "</details>",
    "",
    "<details>",
    "<summary><strong>Libraries for developers</strong></summary>",
    "",
    "Use the [StackAnvil Maven repository](https://github.com/StackAnvil/maven) when building against these libraries. The Fabric add-on already includes them.",
    "",
    `- ${fileLink(downloads.viabedrock)} translates the Bedrock protocol.`,
    `- ${fileLink(downloads.cubeconverter)} converts Bedrock resource packs.`,
    "",
    ...(source
      ? [
          `Source [${source.commit.slice(0, 12)}](https://github.com/${source.repository}/commit/${source.commit})${source.runId ? ` · [Release workflow](https://github.com/${source.repository}/actions/runs/${source.runId})` : ""}`,
          "",
        ]
      : []),
    `ViaFabricPlus comes from [Jenkins build #${viaFabricPlus.build}](https://ci.viaversion.com/job/ViaFabricPlus/${viaFabricPlus.build}/) at [\`${viaFabricPlus.commit.slice(0, 12)}\`](https://github.com/ViaVersion/ViaFabricPlus/commit/${viaFabricPlus.commit}). StackAnvil is independent of ViaVersion.`,
    "",
    "</details>",
  ];
  return `${lines.join("\n")}\n`;
}

async function patchComparison(repository: string, tag: string) {
  const previous = process.env["STACKANVIL_PREVIOUS_TAG"];
  if (!previous) return undefined;
  if (!/^stack-v\d+\.\d+\.\d+$/u.test(previous) || previous === tag)
    throw new Error("Invalid previous StackAnvil tag");
  const diff = await Effect.runPromise(
    git(
      [
        "diff",
        "--name-status",
        "-z",
        "--no-renames",
        "--diff-filter=ADM",
        "--end-of-options",
        `refs/tags/${previous}`,
        "HEAD",
        "--",
        "patches/*/*/*.patch",
      ],
      root,
    ),
  );
  return {
    tag: previous,
    url: `https://github.com/${repository}/compare/${previous}...${encodeURIComponent(tag)}`,
    diff,
  };
}

async function main(): Promise<void> {
  const repository = process.env["GITHUB_REPOSITORY"] ?? "StackAnvil/patches";
  const commit =
    process.env["GITHUB_SHA"] ??
    execFileSync("git", ["rev-parse", "HEAD"], { cwd: root, encoding: "utf8" }).trim();
  const tag =
    process.argv[2] ??
    (process.env["GITHUB_REF_TYPE"] === "tag"
      ? process.env["GITHUB_REF_NAME"]
      : process.env["GITHUB_RUN_NUMBER"]
        ? `stack-v0.0.${process.env["GITHUB_RUN_NUMBER"]}`
        : undefined);
  if (!tag)
    throw new Error("Usage: bun src/release-notes.ts <release-tag> [release-assets-directory]");
  const assetsDir = process.argv[3] ?? join(root, "release");
  const assets = await readdir(assetsDir);
  const downloads = releaseDownloads(repository, tag, assets);
  const [packFile, ...otherPacks] = assets.filter((file) => file.endsWith(".mrpack"));
  if (packFile === undefined || otherPacks.length > 0) throw new Error("Expected one modpack");
  const pack = await modpackTarget(join(assetsDir, packFile));
  const viaFabricPlusPin = await readViaFabricPlusPin();

  const projects: ReleaseNoteProject[] = [];
  for (const id of await targetIds()) {
    const target = await getTarget(id);
    const series = await getSeries(id);
    const url = (group: string, file: string) =>
      `https://github.com/${repository}/blob/${commit}/${["patches", id, group, file].map((value) => encodeURIComponent(value)).join("/")}`;
    projects.push({
      id,
      upstream: target.upstream,
      baseSha: target.baseSha,
      groups: [
        {
          title: groupTitles.setup,
          patches: await Promise.all(
            series.setup.map(async (file) => ({
              title: await patchTitle(id, "setup", file),
              url: url("setup", file),
            })),
          ),
        },
        {
          title: groupTitles.upstreamable,
          patches: series.upstreamable.map((patch) => ({
            title: patch.title,
            url: url("upstreamable", patch.file),
          })),
        },
        ...(await Promise.all(
          (["deferred", "downstream"] as const).map(async (group) => ({
            title: groupTitles[group],
            patches: await Promise.all(
              (series[group] ?? []).map(async (patch) => ({
                title: await patchTitle(id, group, patch.file),
                url: url(group, patch.file),
                reason: patch.reason,
              })),
            ),
          })),
        )),
      ],
    });
  }

  const notes = releaseNotes({
    tag,
    bedrock: await pinnedBedrockRelease(),
    source: { repository, commit, runId: process.env["GITHUB_RUN_ID"] },
    comparison: await patchComparison(repository, tag),
    minecraft: pack.minecraft,
    loader: pack.loader,
    downloads,
    viaFabricPlus: viaFabricPlusPin,
    projects,
  });
  await writeFile(join(assetsDir, "patches.md"), releasePatchList({ tag, projects }));
  await writeFile(join(root, "release-notes.md"), notes);
}

async function patchTitle(id: string, group: string, file: string): Promise<string> {
  const patch = await readFile(join(root, "patches", id, group, file), "utf8");
  return parsePatchMessage(patch).title;
}

if (import.meta.main) await main();
