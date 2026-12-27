import { expect, test } from "bun:test";
import { mkdtemp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Effect } from "effect";
import {
  checkDeferredReviews,
  healthFailed,
  healthMarkdown,
  type HealthReport,
  inspectUpstream,
  patchHealth,
  prerequisiteCycles,
  type ProjectHealth,
} from "../src/health.ts";
import type { Series, Target } from "../src/model.ts";
import { git } from "../src/process.ts";

const runGit = (args: string[], directory: string) => Effect.runPromise(git(args, directory));

const stack = (file: string, project: string, dependency: string): Series => ({
  setup: [],
  deferred: [],
  upstreamable: [
    {
      file,
      title: "feat(test): add fixture",
      prerequisites: [{ project, patch: dependency, reason: "Requires the shared API." }],
    },
  ],
});

test("reports cycles across projects and preserves independent prerequisites", () => {
  expect(
    prerequisiteCycles({
      core: stack("core.patch", "addon", "addon.patch"),
      addon: stack("addon.patch", "core", "core.patch"),
    }),
  ).toEqual([["core/core.patch", "addon/addon.patch", "core/core.patch"]]);
  expect(
    prerequisiteCycles({
      core: { setup: [], deferred: [], upstreamable: [] },
      addon: stack("addon.patch", "core", "core.patch"),
    }),
  ).toEqual([]);
});

test("allows a later patch to supply test-only setup for a production prerequisite", () => {
  const series: Series = {
    setup: [],
    deferred: [],
    upstreamable: [
      {
        file: "feature.patch",
        title: "feat(test): add feature",
        prerequisites: [
          {
            project: "core",
            patch: "agent.patch",
            reason: "Install the test agent.",
            testOnly: true,
          },
        ],
      },
      {
        file: "agent.patch",
        title: "feat(test): extend feature",
        prerequisites: [{ project: "core", patch: "feature.patch", reason: "Edit the feature." }],
      },
    ],
  };
  expect(prerequisiteCycles({ core: series })).toEqual([]);
});

test("offline health rejects a prerequisite file that is not in its project's series", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-health-metadata-"));
  try {
    const patches = join(directory, "patches", "fixture", "upstreamable");
    await mkdir(patches, { recursive: true });
    await writeFile(
      join(directory, "targets.json"),
      JSON.stringify({
        fixture: {
          dependsOn: [],
          upstream: "unused/fixture",
          fork: "unused/fixture",
          prAssignees: [],
          baseBranch: "main",
          baseSha: "base",
          java: "17",
          publication: "unused",
          buildTask: "build",
        },
      }),
    );
    await writeFile(join(patches, "orphan.patch"), "unlisted prerequisite");
    await writeFile(
      join(patches, "feature.patch"),
      "From: Fixture <fixture@example.invalid>\nSubject: feat(test): add fixture\n\nRequires the shared API.\n\n---\n",
    );
    await writeFile(
      join(directory, "patches", "fixture", "series.json"),
      JSON.stringify({
        setup: [],
        deferred: [],
        upstreamable: [
          {
            file: "feature.patch",
            title: "feat(test): add fixture",
            prerequisites: [
              { project: "fixture", patch: "orphan.patch", reason: "Requires the shared API." },
            ],
          },
        ],
      }),
    );
    const report = await patchHealth("all", { repository: directory });
    expect(healthFailed(report)).toBe(true);
    expect(report.errors).toHaveLength(1);
    expect(report.projects[0]?.patches[0]).toMatchObject({
      standalone: "not-run",
      upstreamEquivalent: "not-checked",
      prContext: false,
    });
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("standalone checks report a patch that needs an earlier patch's lines as failed", async () => {
  const globalConfig = process.env["GIT_CONFIG_GLOBAL"];
  process.env["GIT_CONFIG_GLOBAL"] = "/dev/null";
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-health-standalone-"));
  try {
    const upstream = join(directory, "upstream");
    const work = join(directory, "work");
    await mkdir(upstream);
    await runGit(["init", "-b", "main"], upstream);
    await writeFile(join(upstream, "note.txt"), "one\ntwo\nthree\nfour\nfive\nsix\nseven\n");
    await runGit(["add", "note.txt"], upstream);
    await runGit(
      [
        "-c",
        "user.name=Health Test",
        "-c",
        "user.email=test@example.invalid",
        "commit",
        "-m",
        "base",
      ],
      upstream,
    );
    const baseSha = await runGit(["rev-parse", "HEAD"], upstream);
    // Create the patches outside the upstream clone source, as a pr check clone never has their blobs.
    await runGit(["clone", "-q", "--no-local", upstream, work], directory);
    const patchDir = join(directory, "patches", "fixture", "upstreamable");
    await mkdir(patchDir, { recursive: true });
    const commit = async (content: string, file: string) => {
      await writeFile(join(work, "note.txt"), content);
      await runGit(
        [
          "-c",
          "user.name=Health Test",
          "-c",
          "user.email=test@example.invalid",
          "commit",
          "-am",
          "fix(test): update fixture",
          "-m",
          "Exercise standalone checks.",
        ],
        work,
      );
      await writeFile(join(patchDir, file), await runGit(["format-patch", "-1", "--stdout"], work));
    };
    await commit("ONE\ntwo\nthree\nfour\nfive\nsix\nseven\n", "first.patch");
    // Its context includes the first patch's line, but a three-way merge would not conflict.
    await commit("ONE\ntwo\nthree\nFOUR\nfive\nsix\nseven\n", "second.patch");
    const report: ProjectHealth = {
      project: "fixture",
      baseSha,
      pinnedReplay: "not-run",
      upstreamReplay: "not-run",
      errors: [],
      advisories: [],
      patches: ["first.patch", "second.patch"].map((file) => ({
        file,
        group: "upstreamable",
        prerequisites: [],
        prContext: true,
        standalone: "not-run",
        upstreamStandalone: "not-run",
        upstreamEquivalent: "not-checked",
      })),
    };
    await inspectUpstream(
      report,
      {
        dependsOn: [],
        upstream: "unused/fixture",
        fork: "unused/fixture",
        prAssignees: [],
        baseBranch: "main",
        baseSha,
        java: "17",
        publication: "Maven",
        buildTask: "build",
      },
      directory,
      upstream,
    );
    expect(report.patches.map((patch) => patch.standalone)).toEqual(["passed", "failed"]);
    expect(report.pinnedReplay).toBe("passed");
  } finally {
    if (globalConfig === undefined) delete process.env["GIT_CONFIG_GLOBAL"];
    else process.env["GIT_CONFIG_GLOBAL"] = globalConfig;
    await rm(directory, { recursive: true, force: true });
  }
}, 60_000);

// Four upstream inspections run about 80 git commands. A loaded machine can need over 30 seconds.
test("upstream inspection recognizes equivalent patches and rehearses updates without touching editing checkouts", async () => {
  const globalConfig = process.env["GIT_CONFIG_GLOBAL"];
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-health-git-"));
  // A developer's global config can require signed commits and install hooks. Scratch replays
  // must not sign their throwaway commits or run those hooks, so both fail here.
  const hooks = join(directory, "global-hooks");
  await mkdir(hooks);
  for (const hook of ["applypatch-msg", "pre-applypatch", "post-applypatch"])
    await writeFile(join(hooks, hook), "#!/bin/sh\nexit 1\n", { mode: 0o755 });
  const global = join(directory, "global.gitconfig");
  // Git config treats a bare backslash as an escape, so quote the Windows path and use slashes.
  const hooksPath = hooks.replaceAll("\\", "/");
  await writeFile(
    global,
    `[commit]\n\tgpgSign = true\n[gpg]\n\tprogram = false\n[core]\n\thooksPath = "${hooksPath}"\n`,
  );
  process.env["GIT_CONFIG_GLOBAL"] = global;
  try {
    const upstream = join(directory, "upstream");
    await mkdir(upstream);
    await runGit(["init", "-b", "main"], upstream);
    await runGit(["config", "user.name", "Health Test"], upstream);
    await runGit(["config", "user.email", "test@example.invalid"], upstream);
    await runGit(["config", "commit.gpgSign", "false"], upstream);
    const commit = async (content: string) => {
      await writeFile(join(upstream, "note.txt"), content);
      await runGit(["add", "note.txt"], upstream);
      await runGit(
        [
          "commit",
          "-m",
          "fix(test): update fixture",
          "-m",
          "Exercise patch health without network access.",
        ],
        upstream,
      );
      return runGit(["rev-parse", "HEAD"], upstream);
    };
    const baseSha = await commit("base\n");
    const patchDir = join(directory, "patches", "fixture", "upstreamable");
    await mkdir(patchDir, { recursive: true });
    const first = await commit("first\n");
    const firstPatch = await runGit(["format-patch", "-1", "--stdout"], upstream);
    await writeFile(join(patchDir, "first.patch"), firstPatch);
    await commit("second\n");
    await writeFile(
      join(patchDir, "second.patch"),
      await runGit(["format-patch", "-1", "--stdout"], upstream),
    );
    await runGit(["reset", "--hard", first], upstream);
    const editing = join(directory, ".worktrees", "fixture");
    await mkdir(editing, { recursive: true });
    await writeFile(join(editing, "note.txt"), "unexported work\n");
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
    const makeReport = (): ProjectHealth => ({
      project: "fixture",
      baseSha,
      pinnedReplay: "not-run",
      upstreamReplay: "not-run",
      errors: [],
      advisories: [],
      patches: ["first.patch", "second.patch"].map((file) => ({
        file,
        group: "upstreamable",
        prerequisites: file === "second.patch" ? ["fixture/first.patch"] : [],
        prContext: true,
        standalone: "not-run",
        upstreamStandalone: "not-run",
        upstreamEquivalent: "not-checked",
      })),
    });
    const report = makeReport();
    await inspectUpstream(report, target, directory, upstream);
    expect(report.errors).toEqual([]);
    expect(report.pinnedReplay).toBe("passed");
    expect(report.upstreamReplay).toBe("passed");
    expect(report.patches.map((patch) => patch.upstreamEquivalent)).toEqual(["present", "absent"]);
    expect(report.patches.map((patch) => patch.standalone)).toEqual(["passed", "not-run"]);

    await runGit(["revert", "--no-commit", first], upstream);
    await runGit(["commit", "-m", "fix(test): revert upstream fixture"], upstream);
    const reverted = makeReport();
    await inspectUpstream(reverted, target, directory, upstream);
    expect(reverted.patches[0]?.upstreamEquivalent).toBe("absent");
    expect(reverted.upstreamReplay).toBe("passed");
    expect(reverted.advisories).toHaveLength(1);
    await runGit(["reset", "--hard", first], upstream);

    await commit("upstream conflict\n");
    const conflict = makeReport();
    await inspectUpstream(conflict, target, directory, upstream);
    expect(conflict.pinnedReplay).toBe("passed");
    expect(conflict.upstreamReplay).toBe("failed");
    expect(conflict.errors).toEqual([]);
    expect(conflict.advisories).toHaveLength(2);
    expect(await readFile(join(editing, "note.txt"), "utf8")).toBe("unexported work\n");
    expect(await readFile(join(patchDir, "first.patch"), "utf8")).toBe(firstPatch);

    await writeFile(join(patchDir, "first.patch"), "invalid patch\n");
    const invalid = makeReport();
    await inspectUpstream(invalid, target, directory, upstream);
    expect(invalid.pinnedReplay).toBe("failed");
    expect(invalid.errors).toHaveLength(1);
  } finally {
    if (globalConfig === undefined) delete process.env["GIT_CONFIG_GLOBAL"];
    else process.env["GIT_CONFIG_GLOBAL"] = globalConfig;
    await rm(directory, { recursive: true, force: true });
  }
}, 120_000);

test("the first upstream patch stays visible when a later one is easier to apply", () => {
  const first = {
    file: "needs-core.patch",
    group: "upstreamable",
    prerequisites: ["core/prerequisite.patch"],
    prContext: true,
    standalone: "not-run",
    upstreamStandalone: "not-run",
    upstreamEquivalent: "absent",
  } satisfies ProjectHealth["patches"][number];
  const report: HealthReport = {
    schema: 1,
    generatedAt: "today",
    errors: [],
    projects: [
      {
        project: "addon",
        baseSha: "base",
        pinnedReplay: "passed",
        upstreamReplay: "passed",
        patches: [
          { ...first, file: "build.patch", group: "setup" },
          first,
          {
            ...first,
            file: "ready.patch",
            prerequisites: [],
            standalone: "passed",
            upstreamStandalone: "passed",
          },
        ],
        errors: [],
        advisories: [],
      },
    ],
  };
  const summary = healthMarkdown(report).split("## addon")[0]!;
  expect(summary).toContain("needs-core.patch");
  expect(summary).toContain("Wait for core/prerequisite.patch");
  expect(summary).not.toContain("ready.patch");
});

test("shared deferred PRs are checked once and unreadable PRs remain decisions for review", async () => {
  const patches = ["1", "1", "2", "3", "4"].map(
    (id, index) =>
      ({
        file: `${index}.patch`,
        group: "deferred",
        reason: `Covered by [work ${id}](https://github.com/example/core/pull/${id}).`,
        prContext: false,
        prerequisites: [],
        standalone: "not-run",
        upstreamStandalone: "not-run",
        upstreamEquivalent: "not-checked",
      }) satisfies ProjectHealth["patches"][number],
  );
  const project: ProjectHealth = {
    project: "core",
    baseSha: "base",
    pinnedReplay: "passed",
    upstreamReplay: "not-run",
    patches,
    errors: [],
    advisories: [],
  };
  const report: HealthReport = { schema: 1, generatedAt: "today", projects: [project], errors: [] };
  const seen: string[] = [];
  await checkDeferredReviews(report, async (url) => {
    seen.push(url);
    if (url.endsWith("/1")) return "merged";
    if (url.endsWith("/2")) return "closed";
    if (url.endsWith("/3")) return "open";
    throw new Error("unavailable");
  });
  const result = healthMarkdown(report);
  expect(seen).toHaveLength(4);
  expect(result).toContain("merged, 2 patches");
  expect(result).toContain("replacement PR");
  expect(result).toContain("open, 1 patch");
  expect(result).toContain("unknown, 1 patch");
  expect(result).toContain("Covered by [work 4]");
  expect(healthFailed(report)).toBe(false);
  expect(project.patches.map((patch) => patch.group)).toEqual(Array(5).fill("deferred"));
});
