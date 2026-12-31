import { expect, test } from "bun:test";
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";
import { Effect } from "effect";
import type { Target } from "../src/model.ts";
import { git } from "../src/process.ts";
import { configureLongPaths } from "../src/stack.ts";
import { affectedProjects, replayStack, runGit as runVerifyGit } from "../src/stack-verify.ts";

const runGit = (args: string[], directory: string) => Effect.runPromise(git(args, directory));

test.skipIf(process.platform !== "win32")(
  "importing the stack helper leaves an unrelated Git command's long-path setting unchanged",
  async () => {
    const directory = await mkdtemp(join(tmpdir(), "stackanvil-longpaths-"));
    try {
      await runGit(["init", "-q", "-b", "main"], directory);
      const stackModule = pathToFileURL(join(import.meta.dir, "..", "src", "stack.ts")).href;
      const script = [
        `await import(${JSON.stringify(stackModule)});`,
        'const { execFileSync } = await import("node:child_process");',
        'const setting = execFileSync("git", ["config", "--get", "core.longpaths"], { encoding: "utf8" });',
        "process.stdout.write(JSON.stringify({ setting: setting.trim(), count: process.env.GIT_CONFIG_COUNT }));",
      ].join("\n");
      const child = Bun.spawn([process.execPath, "-e", script], {
        cwd: directory,
        env: {
          ...Bun.env,
          GIT_CONFIG_COUNT: "1",
          GIT_CONFIG_KEY_0: "core.longpaths",
          GIT_CONFIG_VALUE_0: "false",
          GIT_CONFIG_GLOBAL: "/dev/null",
          GIT_CONFIG_NOSYSTEM: "1",
        },
        stdout: "pipe",
        stderr: "pipe",
      });
      const [output, error, code] = await Promise.all([
        new Response(child.stdout).text(),
        new Response(child.stderr).text(),
        child.exited,
      ]);
      expect(error).toBe("");
      expect(code).toBe(0);
      expect(JSON.parse(output)).toEqual({ setting: "false", count: "1" });
    } finally {
      await rm(directory, { recursive: true, force: true });
    }
  },
);

test.skipIf(process.platform !== "win32")(
  "every Git command passes the Windows long-path setting explicitly",
  async () => {
    const directory = await mkdtemp(join(tmpdir(), "stackanvil-longpaths-"));
    const saved = {
      global: process.env["GIT_CONFIG_GLOBAL"],
      system: process.env["GIT_CONFIG_NOSYSTEM"],
      count: process.env["GIT_CONFIG_COUNT"],
    };
    try {
      await runGit(["init", "-q", "-b", "main"], directory);
      process.env["GIT_CONFIG_GLOBAL"] = "/dev/null";
      process.env["GIT_CONFIG_NOSYSTEM"] = "1";
      delete process.env["GIT_CONFIG_COUNT"];
      expect(await Effect.runPromise(git(["config", "--get", "core.longpaths"], directory))).toBe(
        "true",
      );
      expect(await runVerifyGit(["config", "--get", "core.longpaths"], directory)).toBe("true");
    } finally {
      if (saved.global === undefined) delete process.env["GIT_CONFIG_GLOBAL"];
      else process.env["GIT_CONFIG_GLOBAL"] = saved.global;
      if (saved.system === undefined) delete process.env["GIT_CONFIG_NOSYSTEM"];
      else process.env["GIT_CONFIG_NOSYSTEM"] = saved.system;
      if (saved.count === undefined) delete process.env["GIT_CONFIG_COUNT"];
      else process.env["GIT_CONFIG_COUNT"] = saved.count;
      await rm(directory, { recursive: true, force: true });
    }
  },
);

test.skipIf(process.platform !== "win32")(
  "a managed checkout keeps core.longpaths after the long-path setting is applied",
  async () => {
    const directory = await mkdtemp(join(tmpdir(), "stackanvil-longpaths-"));
    try {
      await runGit(["init", "-q", "-b", "main"], directory);
      await Effect.runPromise(configureLongPaths(directory));
      expect(await runGit(["config", "--local", "--get", "core.longpaths"], directory)).toBe(
        "true",
      );
    } finally {
      await rm(directory, { recursive: true, force: true });
    }
  },
);

test("pushes that change a stack's patches or the pinned bases select the stacks to replay", () => {
  const ids = ["viabedrock", "viafabricplus-bedrock"];
  expect(affectedProjects(["patches/viabedrock/series.json", "docs/x.md"], ids)).toEqual([
    "viabedrock",
  ]);
  for (const file of ["targets.json", "cubeconverter.json", "cubeconverter.init.gradle"]) {
    expect(affectedProjects([file], ids)).toEqual(ids);
  }
  expect(affectedProjects(["docs/x.md", "patches/unknown/a.patch"], ids)).toEqual([]);
});

test("replay reports the first patch that no longer applies, even inside a hook's Git environment", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-verify-"));
  const hookGitDir = process.env["GIT_DIR"];
  try {
    const upstream = join(directory, "upstream");
    await mkdir(upstream);
    await runGit(["init", "-q", "-b", "main"], upstream);
    await runGit(["config", "user.name", "Verify Test"], upstream);
    await runGit(["config", "user.email", "test@example.invalid"], upstream);
    await runGit(["config", "commit.gpgSign", "false"], upstream);
    const commit = async (content: string) => {
      await writeFile(join(upstream, "note.txt"), content);
      await runGit(["add", "note.txt"], upstream);
      await runGit(
        ["commit", "-q", "-m", "fix(test): update note", "-m", "Exercise replay."],
        upstream,
      );
      return runGit(["rev-parse", "HEAD"], upstream);
    };
    const baseSha = await commit("base\n");
    const patches = join(directory, "patches", "fixture", "upstreamable");
    await mkdir(patches, { recursive: true });
    await commit("first\n");
    await writeFile(
      join(patches, "first.patch"),
      await runGit(["format-patch", "-1", "--stdout"], upstream),
    );
    await commit("second\n");
    await writeFile(
      join(patches, "second.patch"),
      await runGit(["format-patch", "-1", "--stdout"], upstream),
    );
    const series = (files: string[]) =>
      writeFile(
        join(directory, "patches", "fixture", "series.json"),
        JSON.stringify({
          setup: [],
          deferred: [],
          upstreamable: files.map((file) => ({ file, title: "fix(test): update note" })),
        }),
      );
    const target: Target = {
      dependsOn: [],
      upstream: "unused/fixture",
      fork: "unused/fixture",
      prAssignees: [],
      baseBranch: "main",
      baseSha,
      java: "17",
      publication: "Maven",
      buildTask: "build",
    };
    await writeFile(join(directory, "targets.json"), JSON.stringify({ fixture: target }));
    const scratch = join(directory, "scratch");
    await mkdir(scratch);
    // Git exports GIT_DIR to hooks. Scratch commands must not act on that repository.
    process.env["GIT_DIR"] = join(upstream, ".git");

    await series(["first.patch", "second.patch"]);
    expect(await replayStack("fixture", target, directory, scratch, upstream)).toBeUndefined();

    // A failed Java check must block the push and leave no disposable checkout behind.
    const check = async (_id: string, checkout: string) => {
      expect(await readFile(join(checkout, "note.txt"), "utf8")).toBe("second\n");
      throw new Error("Java tests failed");
    };
    await expect(
      replayStack("fixture", target, directory, scratch, upstream, check),
    ).rejects.toThrow("Java tests failed");
    expect(await readdir(scratch)).toEqual([]);

    // Without the first patch, the second patch's preimage is missing, as after a textual rebase.
    await series(["second.patch"]);
    expect(await replayStack("fixture", target, directory, scratch, upstream)).toBe(
      join("patches", "fixture", "upstreamable", "second.patch"),
    );
    delete process.env["GIT_DIR"];
    expect(await runGit(["rev-parse", "HEAD"], upstream)).not.toBe(baseSha);
  } finally {
    if (hookGitDir === undefined) delete process.env["GIT_DIR"];
    else process.env["GIT_DIR"] = hookGitDir;
    await rm(directory, { recursive: true, force: true });
  }
}, 60_000);

test.each([
  "oreui/oreui-core",
  "persona",
  "bedrock-particles",
  "bedrock-party",
  "bedrock-realms",
  "bedrock-servers",
  "bedrock-replay",
  "bedrock-social",
  "bedrock-models",
  "bedrock-interactions",
  "bedrock-emotes",
  "bedrock-marketplace",
])("changes in libs/%s check the consuming add-on", (library) => {
  expect(
    affectedProjects(
      [`libs/${library}/src/main/java/Example.java`],
      ["viaproxy", "viafabricplus-bedrock"],
    ),
  ).toEqual(["viafabricplus-bedrock"]);
});

test.each([
  "nethernet",
  "bedrock-camera",
  "bedrock-movement",
  "bedrock-forms",
  "bedrock-environment",
  "bedrock-blocks",
  "bedrock-inventory",
  "bedrock-maps",
  "bedrock-palettes",
  "bedrock-biomes",
  "bedrock-molang",
  "bedrock-items",
  "bedrock-bridge",
  "bedrock-creative",
  "bedrock-cooking",
  "bedrock-pack-conversion",
  "bedrock-blob-cache",
  "bedrock-containers",
  "bedrock-resource-packs",
  "bedrock-actors",
  "bedrock-animation",
  "bedrock-chunks",
  "bedrock-structures",
  "bedrock-dialogue",
  "bedrock-skins",
  "bedrock-audio",
  "bedrock-assets",
  "bedrock-shapes",
  "bedrock-text",
  "bedrock-commands",
  "bedrock-lighting",
  "bedrock-fonts",
  "bedrock-hud",
  "bedrock-crafting",
  "json-ui",
])("%s changes check both clients and the shared ViaBedrock adapter", (library) => {
  const targets = ["viabedrock", "viafabricplus-bedrock", "viaproxy"];
  expect(affectedProjects([`libs/${library}/build.gradle`], targets)).toEqual(targets);
});

test("shared library conventions check every Java consumer", () => {
  const targets = ["viabedrock", "viafabricplus-bedrock", "viaproxy"];
  expect(affectedProjects(["libs/java-library.gradle"], targets)).toEqual(targets);
});
