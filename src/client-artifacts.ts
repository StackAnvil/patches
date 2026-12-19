import { stackJarSuffix } from "./artifact-names.ts";
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import { basename, join } from "node:path";
import { Schema } from "effect";
import { parseJson } from "./guards.ts";
import { root } from "./model.ts";
import { verifyPinnedManifest, type ViaFabricPlusPin } from "./viafabricplus.ts";
import { execFileAsync as execute } from "./process.ts";

/**
 * The Java client that StackAnvil targets. Managed Prism instances, bundles, and test servers use
 * these versions, and the built client JARs must depend on this Minecraft version.
 */
export const javaTarget = { minecraft: "26.4.1", fabricLoader: "0.20.1" } as const;

/** The StackAnvil-owned client mod in mods/foundry-companion. It ships beside the add-on in each client bundle. */
export const companionProject = "foundry-companion";
export const companionModId = "stackanvil_foundry";

const ArtifactManifestSchema = Schema.Struct({
  baseSha: Schema.optionalKey(Schema.String),
  jenkinsBuild: Schema.optionalKey(Schema.Finite),
  apiSha256: Schema.optionalKey(Schema.String),
  artifacts: Schema.Struct({ file: Schema.String, sha256: Schema.String }).pipe(
    Schema.Array,
    Schema.mutable,
  ),
});
const FabricModSchema = Schema.Struct({
  id: Schema.String,
  depends: Schema.Struct({ minecraft: Schema.String }),
  jars: Schema.Struct({ file: Schema.String }).pipe(Schema.Array, Schema.optionalKey),
});
type FabricMod = typeof FabricModSchema.Type;

export async function artifact(
  project: string,
  artifactsDir = join(root, "dist"),
  pin?: ViaFabricPlusPin,
): Promise<string> {
  const dir = join(artifactsDir, project);
  const manifest = parseJson(
    ArtifactManifestSchema,
    await readFile(join(dir, "manifest.json"), "utf8"),
  );
  const [entry] = manifest.artifacts;
  if (!entry || manifest.artifacts.length !== 1)
    throw new Error(`Expected one ${project} release JAR`);
  if (project === "viafabricplus") await verifyPinnedManifest(manifest, pin);
  if (basename(entry.file) !== entry.file || !entry.file.endsWith(".jar"))
    throw new Error(`Invalid ${project} release JAR name`);
  const file = join(dir, entry.file);
  const digest = createHash("sha256")
    .update(Buffer.from(await Bun.file(file).arrayBuffer()))
    .digest("hex");
  if (digest !== entry.sha256) throw new Error(`Build checksum failed for ${project}`);
  return file;
}

async function mod(file: string): Promise<FabricMod> {
  const { stdout } = await execute("unzip", ["-p", file, "fabric.mod.json"], {
    maxBuffer: 1024 * 1024,
  });
  return parseJson(FabricModSchema, stdout);
}

export async function clientArtifacts(artifactsDir = join(root, "dist"), pin?: ViaFabricPlusPin) {
  const baseJar = await artifact("viafabricplus", artifactsDir, pin);
  const addonJar = await artifact("viafabricplus-bedrock", artifactsDir);
  const companionJar = await artifact(companionProject, artifactsDir);
  const [base, addon, companion] = await Promise.all([
    mod(baseJar),
    mod(addonJar),
    mod(companionJar),
  ]);
  if (
    base.id !== "viafabricplus" ||
    addon.id !== "viafabricplus-bedrock" ||
    companion.id !== companionModId
  )
    throw new Error("The Fabric mod IDs do not match the expected stack");
  if (base.depends.minecraft !== addon.depends.minecraft)
    throw new Error("ViaFabricPlus and its Bedrock add-on target different Minecraft versions");
  for (const [name, modules] of [
    ["ViaBedrock", ["viabedrock"]],
    ["cubeconverter", ["cubeconverter", "vv-json"]],
  ] as const) {
    if (
      !addon.jars?.some(
        ({ file }) =>
          modules.some((module) => basename(file).toLowerCase().startsWith(`${module}-`)) &&
          stackJarSuffix.test(file),
      )
    ) {
      throw new Error(`The add-on does not embed the StackAnvil ${name} JAR`);
    }
  }
  if (base.depends.minecraft !== javaTarget.minecraft)
    throw new Error(
      `The client JARs target Minecraft ${base.depends.minecraft}, but javaTarget in src/client-artifacts.ts names ${javaTarget.minecraft}`,
    );
  if (companion.depends.minecraft !== addon.depends.minecraft)
    throw new Error(
      "The Foundry companion and the Bedrock add-on target different Minecraft versions",
    );
  const buildId = stackJarSuffix.exec(basename(addonJar))?.[1];
  return {
    bundleName: `StackAnvil-${javaTarget.minecraft}${buildId ? `-v${buildId}` : ""}`,
    baseJar,
    addonJar,
    companionJar,
    version: javaTarget.minecraft,
    loader: javaTarget.fabricLoader,
  };
}
