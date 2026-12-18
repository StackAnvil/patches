import { execFileSync } from "node:child_process";
import { readFile, readdir, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { getSeries, getTarget, root, targetIds } from "./model.ts";
import { modpackTarget } from "./modpack.ts";
import { parsePatchMessage } from "./patch-message.ts";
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

function setupLinks(downloads: Record<ReleaseDownloadId, ReleaseDownload>): string[] {
  return [
    `- ${fileLink(downloads.addon)} for the Bedrock add-on`,
    `- ${fileLink(downloads.viafabricplus)} for ViaFabricPlus, the exact upstream build this release is tested with`,
  ];
}

/** The release body. Players see what to download first; reference lists fold away. */
export function releaseNotes({
  tag,
  minecraft,
  loader,
  downloads,
  viaFabricPlus,
  projects,
}: ReleaseNotesInput): string {
  const version = tag.replace(/^stack-v/u, "");
  const lines = [
    `# StackAnvil ${version}`,
    "",
    `Play Bedrock Edition servers from Minecraft Java Edition ${minecraft}.`,
    "",
    "Pick one setup. All of them join the same Bedrock servers.",
    "",
    "## Fabric mods",
    "",
    "**Recommended.** Runs inside your client and adds the Bedrock Friends, Realms, and LAN menus.",
    "",
    "Download both files, then:",
    "",
    ...setupLinks(downloads),
    "",
    `1. Install Fabric Loader ${loader} for Minecraft Java Edition ${minecraft}.`,
    "2. Put both files in the client's `mods` folder. Keep only one ViaFabricPlus JAR there.",
    "3. In **Multiplayer**, add the Bedrock server and set its ViaFabricPlus version to Bedrock.",
    "",
    "The add-on already includes ViaBedrock and CubeConverter, so do not add those JARs to `mods`. The add-on is also on [CurseForge](https://www.curseforge.com/minecraft/mc-mods/stackanvil-bedrock-addon-for-viafabricplus).",
    "",
    "## Client modpack",
    "",
    "A prepared Fabric client with both mods. Import one file and launch.",
    "",
    `- ${fileLink(downloads.modpack)}`,
    "",
    "1. Import the pack into Modrinth App, Prism Launcher, or ATLauncher.",
    "2. Launch the new instance and sign in with your Java Edition account.",
    "3. In **Multiplayer**, add the Bedrock server and set its ViaFabricPlus version to Bedrock.",
    "",
    "The pack sets the Minecraft version and Fabric Loader for you, and includes the JARs from this release, including the optional Foundry companion.",
    "",
    "## ViaProxy",
    "",
    "A separate program beside your normal client. Use it when you cannot install mods.",
    "",
    `- ${fileLink(downloads.viaproxy)}`,
    "",
    "1. Put the JAR in its own folder and run it.",
    "2. Enter the Bedrock server address and the server's Bedrock version, then select **Start**.",
    "3. In Java Edition, open **Multiplayer** and join the address ViaProxy shows.",
    "",
    "ViaProxy has no in-game Bedrock menus. Friends, Realms, and LAN worlds need the Fabric mods.",
    "",
    "<details>",
    "<summary><strong>Optional: Bedrock Foundry companion</strong></summary>",
    "",
    fileLink(downloads.companion),
    "",
    "Adds your [Bedrock Foundry](https://github.com/StackAnvil/BedrockFoundry) servers to the ViaFabricPlus server list. It starts a server when you join it and stops it when you quit the game. Install it beside the Bedrock add-on. The companion includes Bedrock Foundry for x86-64 Windows and Linux. Select **Open Foundry** to set up a server.",
    "",
    "</details>",
    "",
    "## What changed",
    "",
    "StackAnvil builds from patched forks of upstream projects. Setup patches only configure our builds; the rest are changes for the upstream project. Open a patch to read its full commit.",
    "",
  ];

  for (const project of projects) {
    const count = patchCount(project);
    if (count === 0) continue;
    lines.push(
      "<details>",
      `<summary><strong>${projectTitles[project.id] ?? project.id}</strong> · ${count} ${count === 1 ? "patch" : "patches"}</summary>`,
      "",
      `Upstream base: [\`${project.baseSha.slice(0, 12)}\`](https://github.com/${project.upstream}/commit/${project.baseSha})`,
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

  lines.push(
    "<details>",
    "<summary><strong>Libraries for developers</strong></summary>",
    "",
    "These are libraries, not Fabric mods. Download them only if you build against them.",
    "",
    `- ${fileLink(downloads.viabedrock)} translates the Bedrock protocol.`,
    `- ${fileLink(downloads.cubeconverter)} converts Bedrock resource packs.`,
    "",
    "The [StackAnvil Maven repository](https://github.com/StackAnvil/maven) publishes all four StackAnvil builds.",
    "",
    "</details>",
    "",
    "<details>",
    "<summary><strong>Validation and caveats</strong></summary>",
    "",
    "The asset list has `validation.json` and `validation.md` with this release's checks and known coverage gaps. They do not prove native Bedrock parity.",
    "",
    "These builds are experimental and include changes that may still be under upstream review. Test them before a long session or a production server.",
    "",
    `The ViaFabricPlus JAR is an unchanged copy of [upstream Jenkins build #${viaFabricPlus.build}](https://ci.viaversion.com/job/ViaFabricPlus/${viaFabricPlus.build}/), which builds [\`${viaFabricPlus.commit.slice(0, 12)}\`](https://github.com/ViaVersion/ViaFabricPlus/commit/${viaFabricPlus.commit}) as version ${viaFabricPlus.version}. StackAnvil is independent of ViaVersion.`,
    "",
    "</details>",
  );

  return `${lines.join("\n")}\n`;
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
    minecraft: pack.minecraft,
    loader: pack.loader,
    downloads,
    viaFabricPlus: viaFabricPlusPin,
    projects,
  });
  await writeFile(join(root, "release-notes.md"), notes);
}

async function patchTitle(id: string, group: string, file: string): Promise<string> {
  const patch = await readFile(join(root, "patches", id, group, file), "utf8");
  return parsePatchMessage(patch).title;
}

if (import.meta.main) await main();
