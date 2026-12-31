import { cubeModuleNames, stackJarSuffix } from "./artifact-names.ts";
import { createHash } from "node:crypto";
import { copyFile, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { basename, join } from "node:path";
import { Effect, Schema } from "effect";
import { parseJson } from "./guards.ts";
import { bundleModpack } from "./modpack.ts";
import { cubeConverterTarget } from "./cubeconverter.ts";
import { releaseProjects } from "./dependencies.ts";
import { root } from "./model.ts";
import { verifyPinnedManifest, type ViaFabricPlusPin } from "./viafabricplus.ts";
import { companionProject } from "./client-artifacts.ts";
import {
  buildArtifactEvidence,
  requireReleaseEvidence,
  validationMarkdown,
  type ValidationReport,
  ValidationReportSchema,
} from "./validation.ts";
import { git } from "./process.ts";
import { print, printError } from "./output.ts";

const ArtifactManifestSchema = Schema.Struct({
  target: Schema.String,
  auxiliaryArtifacts: Schema.Struct({
    name: Schema.Literals(cubeModuleNames),
    file: Schema.String,
    sha256: Schema.String,
    pomSha256: Schema.String,
  }).pipe(Schema.Array, Schema.optionalKey),
  baseSha: Schema.optionalKey(Schema.String),
  sourceSha256: Schema.optionalKey(Schema.String),
  jenkinsBuild: Schema.optionalKey(Schema.Finite),
  apiSha256: Schema.optionalKey(Schema.String),
  artifacts: Schema.Struct({ file: Schema.String, sha256: Schema.String }).pipe(
    Schema.Array,
    Schema.mutable,
  ),
});

export async function prepareReleaseAssets(
  artifactsDir: string,
  outputDir: string,
  projects: readonly string[],
  viaFabricPlusPin?: ViaFabricPlusPin,
): Promise<string[]> {
  await rm(outputDir, { recursive: true, force: true });
  await mkdir(outputDir, { recursive: true });
  const names = new Set<string>();

  for (const project of [...projects, "viafabricplus", companionProject]) {
    const projectDir = join(artifactsDir, project);
    const manifest = parseJson(
      ArtifactManifestSchema,
      await readFile(join(projectDir, "manifest.json"), "utf8"),
    );
    const [artifact] = manifest.artifacts;
    if (manifest.target !== project || artifact === undefined || manifest.artifacts.length !== 1) {
      throw new Error(`Expected one ${project} release JAR in its build manifest`);
    }
    if (project === "cubeconverter") {
      const pin = await cubeConverterTarget(root);
      if (manifest.baseSha !== pin.baseSha || manifest.sourceSha256 !== pin.sha256)
        throw new Error("CubeConverter build manifest does not match cubeconverter.json");
    }
    if (project === "viafabricplus") await verifyPinnedManifest(manifest, viaFabricPlusPin);
    if (
      basename(artifact.file) !== artifact.file ||
      (project === "viafabricplus"
        ? !/^ViaFabricPlus-[^/]+\.jar$/u.test(artifact.file)
        : project === companionProject
          ? !/^stackanvil-foundry-companion-[^/]+\.jar$/u.test(artifact.file)
          : !stackJarSuffix.test(artifact.file))
    ) {
      throw new Error(`Invalid ${project} release JAR name: ${artifact.file}`);
    }
    const bytes = await readFile(join(projectDir, artifact.file));
    const digest = createHash("sha256").update(bytes).digest("hex");
    if (digest !== artifact.sha256) throw new Error(`Build checksum failed for ${project}`);
    if (names.has(artifact.file)) throw new Error(`Duplicate release asset: ${artifact.file}`);
    names.add(artifact.file);
    await copyFile(join(projectDir, artifact.file), join(outputDir, artifact.file));
    for (const module of manifest.auxiliaryArtifacts ?? []) {
      if (
        project !== "cubeconverter" ||
        !artifact.file.startsWith("cubeconverter-") ||
        module.file !== artifact.file.replace(/^cubeconverter-/u, `${module.name}-`)
      )
        throw new Error(`Invalid CubeConverter module: ${module.file}`);
      if (names.has(module.file)) throw new Error(`Duplicate release asset: ${module.file}`);
      const jar = await readFile(join(projectDir, "maven", module.file));
      const pom = await readFile(join(projectDir, "maven", module.file.replace(/\.jar$/u, ".pom")));
      if (
        createHash("sha256").update(jar).digest("hex") !== module.sha256 ||
        createHash("sha256").update(pom).digest("hex") !== module.pomSha256
      )
        throw new Error(`Build checksum failed for ${module.name}`);
      names.add(module.file);
      await writeFile(join(outputDir, module.file), jar);
    }
    if (project === "viafabricplus-bedrock" || project === "viafabricplus") {
      const manifestName = `${project}-manifest.json`;
      names.add(manifestName);
      await copyFile(join(projectDir, "manifest.json"), join(outputDir, manifestName));
    }
  }

  // Rebuild from this release's verified JARs, never copy a stale local pack.
  names.add(
    basename(await Effect.runPromise(bundleModpack(artifactsDir, outputDir, viaFabricPlusPin))),
  );
  return [...names];
}

export async function prepareValidatedRelease(
  artifactsDir: string,
  outputDir: string,
  revision: string,
  projects: readonly string[],
  pin?: ViaFabricPlusPin,
): Promise<string[]> {
  const report: ValidationReport = parseJson(
    ValidationReportSchema,
    await readFile(join(artifactsDir, "validation", "release.json"), "utf8"),
  );
  requireReleaseEvidence(
    report,
    revision,
    await buildArtifactEvidence(artifactsDir, { projects, pin }),
  );
  const files = await prepareReleaseAssets(artifactsDir, outputDir, projects, pin);
  await writeFile(join(outputDir, "validation.json"), `${JSON.stringify(report, null, 2)}\n`);
  await writeFile(join(outputDir, "validation.md"), validationMarkdown(report));
  return [...files, "validation.json", "validation.md"];
}

if (import.meta.main) {
  try {
    const files = await prepareValidatedRelease(
      join(root, "artifacts"),
      join(root, "release"),
      await Effect.runPromise(git(["rev-parse", "HEAD"], root)),
      await releaseProjects(),
    );
    print(files.join("\n"));
  } catch (error: unknown) {
    printError(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  }
}
