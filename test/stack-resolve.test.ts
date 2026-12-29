import { afterAll, expect, test } from "bun:test";
import { cp, mkdtemp, mkdir, readFile, rm, symlink, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { type Entry, mergeOrder } from "../src/stack-merge.ts";

const projectRoot = join(import.meta.dir, "..");
const fixtures: string[] = [];
afterAll(async () =>
  Promise.all(fixtures.map((fixture) => rm(fixture, { recursive: true, force: true }))),
);

const env = { ...Bun.env, GIT_CONFIG_GLOBAL: "/dev/null", GIT_EDITOR: "true" };

async function run(
  program: string,
  args: string[],
  cwd: string,
  shouldFail = false,
  extraEnv: Record<string, string> = {},
) {
  const child = Bun.spawn([program, ...args], {
    cwd,
    env: { ...env, ...extraEnv },
    stdout: "pipe",
    stderr: "pipe",
  });
  const [output, error, code] = await Promise.all([
    new Response(child.stdout).text(),
    new Response(child.stderr).text(),
    child.exited,
  ]);
  if ((code === 0) === shouldFail) {
    throw new Error(`${program} ${args.join(" ")} exited ${code}:\n${output}${error}`);
  }
  return `${output}${error}`;
}

const git = async (args: string[], cwd: string) => (await run("git", args, cwd)).trim();

async function identify(dir: string) {
  await git(["config", "user.name", "Patch Test"], dir);
  await git(["config", "user.email", "test@example.invalid"], dir);
}

async function commit(dir: string, file: string, content: string, title: string) {
  await writeFile(join(dir, file), content);
  await git(["add", file], dir);
  await git(["commit", "-m", title, "-m", `Explain why ${title} matters.`], dir);
}

const lines = (prefix: string, changes: Record<number, string> = {}) =>
  Array.from({ length: 12 }, (_, index) => changes[index + 1] ?? `${prefix}${index + 1}`).join(
    "\n",
  ) + "\n";

/**
 * A Git repository of patches for one project. Patch 0001 changes note.txt, and patch 0002 adds
 * c.txt and changes note.txt further down, so editing 0001 rewrites 0002's blob hashes.
 */
async function repositoryFixture({ deferred = false, gradle = "" } = {}) {
  const fixture = await mkdtemp(join(tmpdir(), "stackanvil-resolve-"));
  fixtures.push(fixture);
  const upstream = join(fixture, "upstream");
  const project = join(fixture, "project");
  await mkdir(upstream);
  await git(["init", "-b", "main"], upstream);
  await identify(upstream);
  await commit(upstream, "note.txt", lines("n"), "chore(test): create base");
  if (gradle) await commit(upstream, "build.gradle", gradle, "build: add dependencies");
  const baseSha = await git(["rev-parse", "HEAD"], upstream);

  const patches = join(project, "patches", "fixture");
  for (const group of ["setup", "upstreamable", "deferred"])
    await mkdir(join(patches, group), { recursive: true });
  await cp(join(projectRoot, "src"), join(project, "src"), { recursive: true });
  await mkdir(join(project, "scripts"));
  await cp(
    join(projectRoot, "libs", "bedrock-assets", "bun"),
    join(project, "libs", "bedrock-assets", "bun"),
    { recursive: true },
  );
  await symlink(join(projectRoot, "node_modules"), join(project, "node_modules"));
  await cp(join(projectRoot, ".gitattributes"), join(project, ".gitattributes"));
  await writeFile(join(project, ".gitignore"), "/.worktrees/\n/.stackanvil/\n/node_modules\n");
  await writeFile(
    join(project, "targets.json"),
    JSON.stringify({
      fixture: {
        dependsOn: [],
        upstream: "unused/fixture",
        fork: "unused/fixture",
        prAssignees: [],
        baseBranch: "main",
        baseSha,
        java: "17",
        publication: "unused",
        buildTask: "build",
      },
    }),
  );
  const exportPatch = async (path: string) =>
    writeFile(join(patches, path), await run("git", ["format-patch", "--stdout", "-1"], upstream));
  await commit(upstream, "setup.txt", "setup\n", "chore(test): set up build");
  await exportPatch("setup/0001-setup.patch");
  await commit(upstream, "note.txt", lines("n", { 2: "first" }), "feat(test): first");
  await exportPatch("upstreamable/0001-first.patch");
  await writeFile(join(upstream, "c.txt"), lines("c"));
  await git(["add", "c.txt"], upstream);
  await commit(
    upstream,
    "note.txt",
    lines("n", { 2: "first", 10: "second" }),
    "feat(test): second",
  );
  await exportPatch("upstreamable/0002-second.patch");
  if (deferred) {
    await commit(upstream, "later.txt", "later\n", "feat(test): later");
    await exportPatch("deferred/0003-later.patch");
  }
  await git(["reset", "--hard", baseSha], upstream);
  await writeFile(
    join(patches, "series.json"),
    JSON.stringify({
      setup: ["0001-setup.patch"],
      upstreamable: [
        { file: "0001-first.patch", title: "feat(test): first" },
        { file: "0002-second.patch", title: "feat(test): second" },
      ],
      deferred: deferred ? [{ file: "0003-later.patch", reason: "Upstream PR #1 covers it." }] : [],
    }),
  );
  const checkout = join(project, ".worktrees", "fixture");
  await mkdir(join(project, ".worktrees"));
  await git(["clone", upstream, checkout], fixture);
  await identify(checkout);

  await git(["init", "-b", "main"], project);
  await identify(project);
  await git(["config", "merge.stackanvil-stack.driver", "false"], project);
  await git(["add", "."], project);
  await git(["commit", "-m", "chore(test): add patches"], project);

  const cli = (args: string[], shouldFail = false) =>
    run("bun", [join(project, "src", "cli.ts"), ...args], project, shouldFail);
  /** Edits one line of a file inside a patch and exports the stack. */
  const editPatch = async (patch: string, file: string, content: string) => {
    await cli(["stack", "edit", "fixture", patch]);
    await writeFile(join(checkout, file), content);
    await git(["add", file], checkout);
    await cli(["stack", "rebuild", "fixture"]);
  };
  return { checkout, cli, editPatch, patches, project };
}

test("stack resolve merges both sides' edits of one patch stack during a rebase", async () => {
  const { checkout, cli, editPatch, patches, project } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);

  await git(["checkout", "-b", "feature"], project);
  await cli(["stack", "edit", "fixture", "0001-first.patch"]);
  await git(
    ["commit", "--amend", "-m", "feat(test): rename first", "-m", "Clarify its purpose."],
    checkout,
  );
  await cli(["stack", "rebuild", "fixture"]);
  await editPatch("0002-second.patch", "c.txt", lines("c", { 11: "feature" }));
  await commit(checkout, "d.txt", "d\n", "feat(test): add d");
  await cli(["stack", "add", "fixture", "upstreamable"]);
  await git(["add", "-A", "patches"], project);
  await git(["commit", "-m", "feat(test): change c and add d"], project);

  await git(["checkout", "main"], project);
  await cli(["stack", "sync", "fixture"]);
  // Editing 0001 rewrites 0002's blob hashes, which used to conflict with every edit of 0002.
  await editPatch("0001-first.patch", "note.txt", lines("n", { 2: "uno", 10: "second" }));
  await editPatch("0002-second.patch", "c.txt", lines("c", { 1: "main" }));
  await git(["add", "-A", "patches"], project);
  await git(["commit", "-m", "feat(test): change note and c"], project);

  await git(["checkout", "feature"], project);
  await cli(["stack", "sync", "fixture"]);
  await run("git", ["rebase", "main"], project, true);
  await cli(["stack", "resolve"]);
  await git(["rebase", "--continue"], project);

  const series = JSON.parse(await readFile(join(patches, "series.json"), "utf8"));
  expect(series.upstreamable[0].title).toBe("feat(test): rename first");
  expect(series.upstreamable.map(({ file }: { file: string }) => file)).toEqual([
    "0001-first.patch",
    "0002-second.patch",
    "add-d.patch",
  ]);
  expect(await git(["status", "--porcelain"], project)).toBe("");
  await rm(checkout, { recursive: true, force: true });
  await git(["clone", join(project, "..", "upstream"), checkout], project);
  await cli(["stack", "sync", "fixture"]);
  expect(await readFile(join(checkout, "note.txt"), "utf8")).toBe(
    lines("n", { 2: "uno", 10: "second" }),
  );
  expect(await readFile(join(checkout, "c.txt"), "utf8")).toBe(
    lines("c", { 1: "main", 11: "feature" }),
  );
  expect(await readFile(join(checkout, "d.txt"), "utf8")).toBe("d\n");
}, 600_000);

test("stack resolve stops without changes when both sides change the same lines", async () => {
  const { cli, editPatch, patches, project } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);
  await git(["checkout", "-b", "feature"], project);
  await editPatch("0002-second.patch", "c.txt", lines("c", { 5: "feature" }));
  await git(["commit", "-am", "feat(test): feature c"], project);
  await git(["checkout", "main"], project);
  await cli(["stack", "sync", "fixture"]);
  await editPatch("0002-second.patch", "c.txt", lines("c", { 5: "main" }));
  await git(["commit", "-am", "feat(test): main c"], project);
  await git(["checkout", "feature"], project);
  await cli(["stack", "sync", "fixture"]);
  await run("git", ["rebase", "main"], project, true);
  const conflicted = await readFile(join(patches, "upstreamable", "0002-second.patch"), "utf8");

  expect(await cli(["stack", "resolve"], true)).toContain("their edits overlap");
  expect(await readFile(join(patches, "upstreamable", "0002-second.patch"), "utf8")).toBe(
    conflicted,
  );
}, 600_000);

test("stack add names a patch by its subject and places it before deferred patches", async () => {
  const { checkout, cli, patches } = await repositoryFixture({ deferred: true });
  await cli(["stack", "sync", "fixture"]);
  await commit(checkout, "d.txt", "d\n", "feat(test): add d");
  await writeFile(join(patches, "deferred", "add-d.patch"), "stray\n");
  expect(await cli(["stack", "add", "fixture", "upstreamable"], true)).toContain("already exists");
  await rm(join(patches, "deferred", "add-d.patch"));

  await cli(["stack", "add", "fixture", "upstreamable"]);

  const series = JSON.parse(await readFile(join(patches, "series.json"), "utf8"));
  expect(series.upstreamable.at(-1)).toEqual({ file: "add-d.patch", title: "feat(test): add d" });
  expect(await git(["log", "--format=%s", "-2"], checkout)).toBe(
    "feat(test): later\nfeat(test): add d",
  );
  expect(await readFile(join(patches, "upstreamable", "add-d.patch"), "utf8")).toContain("\n+d\n");
}, 600_000);

test("pr deps names an earlier patch whose lines a patch needs", async () => {
  const { cli, editPatch } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);
  expect(await cli(["pr", "deps", "fixture", "--patch", "0002-second.patch"])).toContain(
    "uses lines from 0 earlier patches",
  );
  // A change next to patch 0001's line takes that line as context.
  await editPatch(
    "0002-second.patch",
    "note.txt",
    lines("n", { 2: "first", 3: "third", 10: "second" }),
  );

  expect(await cli(["pr", "deps", "fixture", "--patch", "0002-second.patch"])).toContain(
    "patches/fixture/upstreamable/0001-first.patch (missing from prerequisites): note.txt",
  );
}, 600_000);

test("pr deps ignores Gradle test setup removed from the upstream change", async () => {
  const { cli, editPatch } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);
  const build = 'dependencies {\n    testImplementation("fixture:1")\n}\n';
  await editPatch("0001-first.patch", "build.gradle", build);
  await editPatch("0002-second.patch", "build.gradle", build.replace("fixture:1", "fixture:2"));

  expect(await cli(["pr", "deps", "fixture", "--patch", "0002-second.patch"])).toContain(
    "uses lines from 0 earlier patches",
  );
}, 600_000);

test("pr deps keeps the last context owner after dropping a test dependency", async () => {
  const gradle = [
    "dependencies {",
    '    testImplementation("fixture:1")',
    '    implementation("library:1")',
    "}",
    "",
    "// upstream",
    "",
  ].join("\n");
  const { cli, editPatch } = await repositoryFixture({ gradle });
  await cli(["stack", "sync", "fixture"]);
  const first = gradle.replace("// upstream", "// feature");
  await editPatch("0001-first.patch", "build.gradle", first);
  await editPatch(
    "0002-second.patch",
    "build.gradle",
    first.replace("fixture:1", "fixture:2").replace("library:1", "library:2"),
  );
  expect(await cli(["pr", "deps", "fixture", "--patch", "0002-second.patch"])).toContain(
    "0001-first.patch (missing from prerequisites): build.gradle",
  );
}, 600_000);

test("pr deps identifies the earlier patch for a file with spaces in its name", async () => {
  const { cli, editPatch } = await repositoryFixture();
  const file = "Data Asset Sources.md";
  await cli(["stack", "sync", "fixture"]);
  await editPatch("0001-first.patch", file, lines("a"));
  await editPatch("0002-second.patch", file, lines("a", { 3: "new source" }));

  expect(await cli(["pr", "deps", "fixture", "--patch", "0002-second.patch"])).toContain(
    `patches/fixture/upstreamable/0001-first.patch (missing from prerequisites): ${file}`,
  );
}, 600_000);

test("generated checkouts in two worktrees borrow objects from one upstream mirror", async () => {
  const { checkout, project } = await repositoryFixture();
  const fixture = join(project, "..");
  await rm(checkout, { recursive: true, force: true });
  // Point the GitHub URL of the fixture target at the local upstream.
  const config = join(fixture, "gitconfig");
  await writeFile(
    config,
    `[url "${join(fixture, "upstream")}"]\n\tinsteadOf = https://github.com/unused/fixture.git\n`,
  );
  const second = join(fixture, "second");
  await git(["worktree", "add", "-q", "--detach", second], project);
  await symlink(join(projectRoot, "node_modules"), join(second, "node_modules"));
  const mirror = join(project, ".git", "stackanvil", "mirrors", "unused__fixture.git");

  for (const worktree of [project, second]) {
    await run(
      "bun",
      [join(worktree, "src", "cli.ts"), "stack", "sync", "fixture"],
      worktree,
      false,
      {
        GIT_CONFIG_GLOBAL: config,
      },
    );
    const alternates = join(
      worktree,
      ".worktrees",
      "fixture",
      ".git",
      "objects",
      "info",
      "alternates",
    );
    expect((await readFile(alternates, "utf8")).trim()).toBe(join(mirror, "objects"));
  }
}, 600_000);

const entry = (file: string, group: Entry["group"] = "upstreamable"): Entry => ({
  file,
  group,
  meta: "{}",
});
const files = (entries: Entry[]) => entries.map(({ group, file }) => `${group}/${file}`);

test("mergeOrder keeps both sides' additions, moves, and removals", () => {
  const base = [entry("a"), entry("b"), entry("c"), entry("x", "deferred")];
  // Ours adds o after a. Theirs removes b, adds t after c, and moves x into upstreamable.
  const ours = [entry("a"), entry("o"), entry("b"), entry("c"), entry("x", "deferred")];
  const theirs = [entry("a"), entry("c"), entry("t"), entry("x")];

  expect(files(mergeOrder(base, ours, theirs))).toEqual([
    "upstreamable/a",
    "upstreamable/o",
    "upstreamable/c",
    "upstreamable/t",
    "upstreamable/x",
  ]);
  const plain = [entry("a"), entry("b"), entry("c"), entry("d")];
  expect(() =>
    mergeOrder(
      plain,
      [entry("d"), entry("a"), entry("b"), entry("c")],
      [entry("a"), entry("d"), entry("b"), entry("c")],
    ),
  ).toThrow("Both sides moved d");
});

test("local policy stays last when deferred and upstreamable patches are added", async () => {
  const { checkout, cli, editPatch } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);
  await commit(checkout, "policy.txt", "local\n", "feat(test): local policy");
  expect(await cli(["stack", "add", "fixture", "downstream"], true)).toContain("needs a reason");
  expect(
    await cli(["stack", "add", "fixture", "deferred", "--reason", "Local policy"], true),
  ).toContain("upstream PR link");
  await cli([
    "stack",
    "add",
    "fixture",
    "downstream",
    "--reason",
    "Only this distribution uses the policy.",
  ]);
  await commit(checkout, "covered.txt", "covered\n", "feat(test): covered");
  await cli([
    "stack",
    "add",
    "fixture",
    "deferred",
    "--reason",
    "See https://github.com/example/project/pull/1",
  ]);
  await commit(checkout, "shared.txt", "shared\n", "feat(test): shared");
  await cli(["stack", "add", "fixture", "upstreamable"]);
  await editPatch("downstream/local-policy.patch", "policy.txt", "edited\n");
  await cli(["stack", "sync", "fixture"]);
  expect(await git(["log", "--format=%s", "-3"], checkout)).toBe(
    "feat(test): local policy\nfeat(test): covered\nfeat(test): shared",
  );
  expect(await readFile(join(checkout, "policy.txt"), "utf8")).toBe("edited\n");
  expect(await cli(["pr", "check", "fixture", "--patch", "local-policy.patch"], true)).toContain(
    "No upstreamable patch local-policy.patch",
  );
}, 600_000);

test("stack resolve keeps a line moved to a later patch when main edits that patch", async () => {
  const { checkout, cli, editPatch, project } = await repositoryFixture();
  await cli(["stack", "sync", "fixture"]);
  await git(["checkout", "--detach"], project);
  await editPatch("0001-first.patch", "note.txt", lines("n", { 6: "earlier" }));
  const expected = lines("n", { 2: "first", 6: "earlier", 10: "second" });
  await editPatch("0002-second.patch", "note.txt", expected);
  await git(["commit", "-am", "refactor: move the first line to the second patch"], project);
  const moved = await git(["rev-parse", "HEAD"], project);

  await git(["checkout", "main"], project);
  await cli(["stack", "sync", "fixture"]);
  await editPatch("0002-second.patch", "c.txt", lines("c", { 2: "main" }));
  await git(["commit", "-am", "fix: edit the second patch"], project);
  await run("git", ["cherry-pick", moved], project, true);
  await cli(["stack", "resolve"]);

  expect(await readFile(join(checkout, "note.txt"), "utf8")).toBe(expected);
  expect(await readFile(join(checkout, "c.txt"), "utf8")).toBe(lines("c", { 2: "main" }));
}, 600_000);
