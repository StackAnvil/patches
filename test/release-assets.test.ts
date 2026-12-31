import { createHash } from "node:crypto";
import { mkdtemp, mkdir, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { expect, test } from "bun:test";
import { prepareReleaseAssets, prepareValidatedRelease } from "../src/release-assets.ts";
import { buildArtifactEvidence, validationSteps, type ValidationReport } from "../src/validation.ts";
import { cubeConverterTarget } from "../src/cubeconverter.ts";
import { releaseProjects } from "../src/dependencies.ts";
import { root } from "../src/model.ts";
import type { ViaFabricPlusPin } from "../src/viafabricplus.ts";
import { writeClientJar } from "./helpers/client-artifacts.ts";
import { companionProject, javaTarget } from "../src/client-artifacts.ts";
import { execFileSync } from "node:child_process";

test("release bundles verified client JARs and ignores stale launcher archives and modpacks", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-release-"));
  try {
    const artifacts = join(directory, "artifacts");
    const output = join(directory, "release");
    const projects = await releaseProjects();
    const cube = await cubeConverterTarget(root);
    const pin = JSON.parse(await readFile(join(root, "viafabricplus.json"), "utf8")) as ViaFabricPlusPin;
    const companionJar = "stackanvil-foundry-companion-1-StackAnvil.0.0.123.jar";
    for (const project of [...projects, "viafabricplus", companionProject]) {
      const projectDir = join(artifacts, project);
      await mkdir(projectDir, { recursive: true });
      const file = project === "viafabricplus" ? `ViaFabricPlus-${pin.version}.jar`
        : project === companionProject ? companionJar : `${project}-1-StackAnvil.0.0.123.jar`;
      const bytes = Buffer.from(project);
      const sha256 = project.startsWith("viafabricplus") || project === companionProject
        ? await writeClientJar(projectDir, file, project)
        : createHash("sha256").update(bytes).digest("hex");
      if (project === "viafabricplus") pin.sha256 = sha256;
      else if (!project.startsWith("viafabricplus") && project !== companionProject) await writeFile(join(projectDir, file), bytes);
      await writeFile(join(projectDir, "pom.xml"), "Maven metadata");
      await writeFile(join(projectDir, "manifest.json"), JSON.stringify({
        target: project,
        ...(project === "cubeconverter" ? { baseSha: cube.baseSha, sourceSha256: cube.sha256 } : {}),
        ...(project === "viafabricplus" ? { baseSha: pin.commit, jenkinsBuild: pin.build, apiSha256: pin.apiSha256 } : {}),
        artifacts: [{ file, sha256 }],
      }));
    }
    await mkdir(join(artifacts, "prism"));
    const prism = `StackAnvil-${javaTarget.minecraft}-Prism-Launcher_Config.zip`;
    await writeFile(join(artifacts, "prism", prism), "Prism config");
    await mkdir(join(artifacts, "modpack"));
    const pack = `StackAnvil-${javaTarget.minecraft}-v0.0.123.mrpack`;
    await writeFile(join(artifacts, "modpack", pack), "Stale pack");

    const modulesDir = join(artifacts, "cubeconverter", "maven");
    const releaseModule = "molang-1-StackAnvil.0.0.123.jar";
    const modulePom = releaseModule.replace(/\.jar$/u, ".pom");
    const moduleManifest = join(artifacts, "cubeconverter", "manifest.json");
    const original = JSON.parse(await readFile(moduleManifest, "utf8"));
    const helper = {
      name: "molang",
      file: releaseModule,
      sha256: createHash("sha256").update("module").digest("hex"),
      pomSha256: createHash("sha256").update("module POM").digest("hex"),
    };
    await mkdir(modulesDir);
    await writeFile(join(modulesDir, releaseModule), "module");
    await writeFile(join(modulesDir, modulePom), "module POM");
    await writeFile(moduleManifest, JSON.stringify({ ...original, auxiliaryArtifacts: [helper] }));

    const released = await prepareReleaseAssets(artifacts, output, projects, pin);
    expect(new Set(released)).toEqual(new Set([
      "viafabricplus-manifest.json", "viafabricplus-bedrock-manifest.json", `ViaFabricPlus-${pin.version}.jar`,
      ...projects.map((project) => `${project}-1-StackAnvil.0.0.123.jar`), companionJar, pack, releaseModule,
    ]));
    expect(new Set(await readdir(output))).toEqual(new Set(released));
    for (const project of ["viafabricplus", "viafabricplus-bedrock", companionProject]) {
      const file = project === "viafabricplus" ? `ViaFabricPlus-${pin.version}.jar`
        : project === companionProject ? companionJar : `${project}-1-StackAnvil.0.0.123.jar`;
      const embedded = execFileSync("unzip", ["-p", join(output, pack), `client-overrides/mods/${file}`]);
      expect(embedded).toEqual(await readFile(join(output, file)));
    }
    await rm(join(artifacts, "prism"), { recursive: true });
    expect(new Set(await prepareReleaseAssets(artifacts, output, projects, pin))).toEqual(new Set(released));
    expect(JSON.parse(await readFile(join(output, "viafabricplus-bedrock-manifest.json"), "utf8"))).toEqual(
      JSON.parse(await readFile(join(artifacts, "viafabricplus-bedrock", "manifest.json"), "utf8")),
    );

    const evidence: ValidationReport = {
      schema: 1, runId: "fixture", revision: "revision", dirty: false, profile: "release",
      startedAt: new Date().toISOString(), finishedAt: new Date().toISOString(), status: "passed",
      environment: { platform: "fixture", arch: "fixture", bun: Bun.version },
      steps: validationSteps("release").map((step) => ({ ...step, status: "passed", exitCode: 0 })),
      artifacts: await buildArtifactEvidence(artifacts, { projects, pin }), limitations: [],
    };
    await mkdir(join(artifacts, "validation"));
    await writeFile(join(artifacts, "validation", "release.json"), JSON.stringify(evidence));
    const validated = await prepareValidatedRelease(artifacts, output, evidence.revision, projects, pin);
    expect(new Set(validated)).toEqual(new Set([...released, "validation.json", "validation.md"]));
    expect(JSON.parse(await readFile(join(output, "validation.json"), "utf8"))).toEqual(evidence);
    await expect(prepareValidatedRelease(artifacts, output, "stale-revision", projects, pin)).rejects.toThrow();
    expect(new Set(await readdir(output))).toEqual(new Set(validated));

    expect(await readFile(join(output, releaseModule), "utf8")).toBe("module");
    await writeFile(join(modulesDir, releaseModule), "wrong build");
    await expect(prepareValidatedRelease(artifacts, output, evidence.revision, projects, pin)).rejects.toThrow(/checksum/i);
    await writeFile(join(modulesDir, releaseModule), "module");
    await writeFile(join(modulesDir, modulePom), "wrong POM");
    await expect(prepareValidatedRelease(artifacts, output, evidence.revision, projects, pin)).rejects.toThrow(/checksum/i);
    await writeFile(join(modulesDir, modulePom), "module POM");
    await writeFile(moduleManifest, JSON.stringify({ ...original, auxiliaryArtifacts: [{ ...helper, file: "molang-1-StackAnvil.0.0.122.jar" }] }));
    await expect(prepareReleaseAssets(artifacts, output, projects, pin)).rejects.toThrow(/module/i);
    await writeFile(moduleManifest, JSON.stringify({ ...original, auxiliaryArtifacts: [helper, helper] }));
    await expect(prepareReleaseAssets(artifacts, output, projects, pin)).rejects.toThrow(/duplicate/i);
    await writeFile(moduleManifest, JSON.stringify({ ...original, baseSha: "stale" }));
    await expect(prepareReleaseAssets(artifacts, output, projects, pin)).rejects.toThrow(/cubeconverter.json/);
    await writeFile(moduleManifest, JSON.stringify(original));
    expect(await prepareReleaseAssets(artifacts, output, projects, pin)).not.toContain(releaseModule);

    const pinnedManifestFile = join(artifacts, "viafabricplus", "manifest.json");
    const pinnedManifest = JSON.parse(await readFile(pinnedManifestFile, "utf8")) as { jenkinsBuild: number };
    pinnedManifest.jenkinsBuild++;
    await writeFile(pinnedManifestFile, JSON.stringify(pinnedManifest));
    await expect(prepareReleaseAssets(artifacts, output, projects, pin)).rejects.toThrow(/does not match/);
    pinnedManifest.jenkinsBuild--;
    await writeFile(pinnedManifestFile, JSON.stringify(pinnedManifest));

    const manifestFile = join(artifacts, projects[0]!, "manifest.json");
    const manifest = JSON.parse(await readFile(manifestFile, "utf8")) as { artifacts: { sha256: string }[] };
    manifest.artifacts[0]!.sha256 = "invalid";
    await writeFile(manifestFile, JSON.stringify(manifest));
    await expect(prepareReleaseAssets(artifacts, output, projects, pin)).rejects.toThrow(/checksum/);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
