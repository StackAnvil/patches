import { modpackPattern } from "./artifact-names.ts";
import { encodeJson, encodeIndentedJson, parseJson } from "./guards.ts";
import { createHash } from "node:crypto";
import { copyFile, mkdir, mkdtemp, readFile, rename, rm, writeFile } from "node:fs/promises";
import { basename, join, resolve } from "node:path";
import { Effect, Schema } from "effect";
import { clientArtifacts } from "./client-artifacts.ts";
import { root } from "./model.ts";
import type { ViaFabricPlusPin } from "./viafabricplus.ts";
import { execFileAsync as execute } from "./process.ts";
import { zipEntries } from "./zip.ts";

// Client overrides keep the verified Jenkins and StackAnvil JARs in the pack.
// Importing does not require a modpack project or URLs for unpublished builds.
/** The client modpack could not be bundled. */
// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
class ModpackError extends Schema.TaggedError<ModpackError, { readonly brand: unique symbol }>()(
  "ModpackError",
  {
    message: Schema.String,
    cause: Schema.Unknown,
  },
) {}

const ModpackIndexSchema = Schema.Struct({
  dependencies: Schema.Struct({ minecraft: Schema.String, "fabric-loader": Schema.String }),
});

/** Reads the game versions from a bundled pack, so release notes describe the file they link. */
export async function modpackTarget(file: string) {
  const index = zipEntries(await readFile(file)).get("modrinth.index.json");
  if (!index) throw new Error(`${basename(file)} has no modrinth.index.json`);
  const { dependencies } = parseJson(ModpackIndexSchema, index().toString("utf8"));
  if (modpackPattern.exec(basename(file))?.[1] !== dependencies.minecraft)
    throw new Error(
      `${basename(file)} does not name its Minecraft ${dependencies.minecraft} target`,
    );
  return {
    file: basename(file),
    minecraft: dependencies.minecraft,
    loader: dependencies["fabric-loader"],
  };
}

export const bundleModpack = Effect.fn("bundleModpack")(function* (
  artifactsPath: string = join(root, "dist"),
  outputPath: string = join(root, "dist", "modpack"),
  pin?: ViaFabricPlusPin,
) {
  return yield* Effect.tryPromise({
    try: async () => {
      const artifactsDir = resolve(artifactsPath);
      const outputDir = resolve(outputPath);
      const { baseJar, addonJar, companionJar, version, loader, bundleName } =
        await clientArtifacts(artifactsDir, pin);
      await mkdir(outputDir, { recursive: true });
      const staging = await mkdtemp(join(outputDir, ".modpack-"));
      try {
        const mods = join(staging, "client-overrides", "mods");
        await mkdir(mods, { recursive: true });
        const content = [];
        for (const jar of [baseJar, addonJar, companionJar]) {
          const file = basename(jar);
          await copyFile(jar, join(mods, file));
          content.push({
            file,
            sha256: createHash("sha256")
              .update(await readFile(join(mods, file)))
              .digest("hex"),
          });
        }
        const versionId = createHash("sha256")
          .update(encodeJson({ version, loader, content }))
          .digest("hex");
        await writeFile(
          join(staging, "modrinth.index.json"),
          `${encodeIndentedJson({
            formatVersion: 1,
            game: "minecraft",
            versionId,
            name: "StackAnvil Bedrock client",
            summary:
              "ViaFabricPlus, the StackAnvil Bedrock add-on, and the Bedrock Foundry companion for Minecraft Java Edition.",
            files: [],
            dependencies: { minecraft: version, "fabric-loader": loader },
          })}\n`,
        );
        const archive = join(staging, "pack.mrpack");
        await execute("zip", ["-q", "-r", archive, "modrinth.index.json", "client-overrides"], {
          cwd: staging,
        });
        await execute("unzip", ["-tq", archive]);
        const output = join(outputDir, `${bundleName}.mrpack`);
        await rename(archive, output);
        return output;
      } finally {
        await rm(staging, { recursive: true, force: true });
      }
    },
    catch: (cause) =>
      ModpackError.make({
        message: cause instanceof Error ? cause.message : String(cause),
        cause,
      }),
  });
});
