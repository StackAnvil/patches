import { downloadVerified } from "./http.ts";
import { mkdir, mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Effect, Schema } from "effect";
import { parseJson } from "./guards.ts";
import type { Target } from "./model.ts";
import { command } from "./process.ts";

const upstream = "AlexProgrammerDE/CubeConverter";
const Pin = Schema.Struct({ commit: Schema.String, sha256: Schema.String });

export type CubeTarget = Omit<Target, "fork" | "prAssignees" | "baseBranch"> & { sha256: string };

export async function cubeConverterTarget(repository: string): Promise<CubeTarget> {
  const { commit, sha256 } = parseJson(
    Pin,
    await readFile(join(repository, "cubeconverter.json"), "utf8"),
  );
  if (!/^[a-f0-9]{40}$/u.test(commit) || !/^[a-f0-9]{64}$/u.test(sha256))
    throw new Error("Invalid CubeConverter commit or source SHA-256");
  return {
    upstream,
    baseSha: commit,
    sha256,
    java: "17",
    publication: "Maven",
    buildTask: "build",
    artifactProject: ":vv-json",
    dependsOn: [],
  };
}

export const cubeSource = Effect.fn("cubeSource")(function* (repository: string, pin: CubeTarget) {
  const scratch = join(repository, ".stackanvil");
  yield* Effect.promise(() => mkdir(scratch, { recursive: true }));
  const directory = yield* Effect.acquireRelease(
    Effect.promise(() => mkdtemp(join(scratch, "cubeconverter-"))),
    (dir) => Effect.promise(() => rm(dir, { recursive: true, force: true, maxRetries: 5 })),
  );
  yield* Effect.promise(async () => {
    const bytes = await downloadVerified(
      `https://codeload.github.com/${upstream}/tar.gz/${pin.baseSha}`,
      pin.sha256,
    );
    await writeFile(join(directory, "source.tar.gz"), bytes);
  });
  yield* command("tar", ["-xzf", "source.tar.gz"], directory);
  return join(directory, `CubeConverter-${pin.baseSha}`);
});
