import { expect, test } from "bun:test";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Effect } from "effect";
import { replay } from "../src/changestack.ts";
import { root } from "../src/model.ts";
import { gitCommand, scratchEnvironment } from "../src/process.ts";

test("source history skips patch metadata, resumes across pin changes and stops at a broken patch", async () => {
  const scratch = join(root, ".stackanvil");
  await mkdir(scratch, { recursive: true });
  const source = await mkdtemp(join(scratch, "history-"));
  const output = join(source, ".stackanvil/changestack/viaproxy.git");
  const patches = join(source, "patches/viaproxy");
  const git = (cwd: string, ...args: string[]) =>
    Effect.runPromise(
      gitCommand(
        ["-c", "user.name=History Fixture", "-c", "user.email=fixture@example.org", ...args],
        cwd,
        scratchEnvironment(),
      ),
    );
  const run = (mode: "backfill" | "sync" | "verify") =>
    Effect.runPromise(replay("viaproxy", mode, source));
  const commit = async (subject: string) => {
    await git(source, "add", "targets.json", "patches");
    await git(source, "commit", "-qm", subject);
    return git(source, "rev-parse", "HEAD");
  };
  const pin = (baseSha: string, upstream?: string) =>
    writeFile(join(source, "targets.json"), JSON.stringify({ viaproxy: { baseSha, upstream } }));
  const patch = (group: string, text: string) =>
    writeFile(
      join(patches, group, "feature.patch"),
      `diff --git a/README.md b/README.md
new file mode 100644
--- /dev/null
+++ b/README.md
@@ -0,0 +1 @@
+${text}
`,
    );
  try {
    await git(source, "init", "-q");
    await git(source, "init", "-q", "--bare", output);
    await git(output, "read-tree", "--empty");
    const empty = await git(output, "write-tree");
    const first = await git(output, "commit-tree", empty, "-m", "initial");
    // The next pin exists only in the repository named by the new snapshot.
    const merged = join(source, ".stackanvil/merged.git");
    await git(source, "init", "-q", "--bare", merged);
    await git(merged, "read-tree", "--empty");
    const second = await git(
      merged,
      "commit-tree",
      await git(merged, "write-tree"),
      "-m",
      "update",
    );
    await git(merged, "update-ref", "refs/heads/main", second);
    await git(output, "config", `url.${merged}.insteadOf`, "https://github.com/fixture/merged.git");
    await git(output, "config", "protocol.https.allow", "never");
    await pin(first);
    await mkdir(join(patches, "custom"), { recursive: true });
    await patch("custom", "old");
    await writeFile(
      join(patches, "series.json"),
      JSON.stringify({ branding: [], features: [], custom: ["feature.patch"] }),
    );
    const original = await commit("feat: introduce example");
    await run("backfill");
    const tip = await git(output, "rev-parse", "main");
    expect(await git(output, "show", "main:README.md")).toBe("old");
    expect(await git(output, "show", "-s", "--format=%B", "main")).toContain(
      "StackAnvil-Commit: " + original,
    );
    await mkdir(join(patches, "downstream"));
    await patch("downstream", "old");
    await writeFile(
      join(patches, "series.json"),
      JSON.stringify({
        setup: [],
        upstreamable: [],
        deferred: [],
        downstream: [{ file: "feature.patch", reason: "local" }],
      }),
    );
    await commit("refactor: migrate the series");
    await pin(second, "fixture/merged");
    await commit("build: advance upstream");
    await patch("downstream", "new");
    await commit("fix: update example");
    await run("sync");
    expect(await git(output, "show", "main:README.md")).toBe("new");
    expect(await git(output, "show", "-s", "--format=%P", "main^")).toBe(tip + " " + second);
    await mkdir(join(source, ".github"));
    await writeFile(join(source, ".github/changestack-notice.md"), "# Read only\n");
    await git(source, "add", ".github");
    await commit("docs: mark generated repositories");
    await run("sync");
    expect(await git(output, "show", "main:README.md")).toBe("# Read only\n\nnew");
    expect(await git(output, "show", "main^:README.md")).toBe("new");
    await patch("downstream", "updated");
    await commit("docs: update the upstream README");
    await run("sync");
    expect(await git(output, "show", "main:README.md")).toBe("# Read only\n\nupdated");
    // The mirror skips unrelated work, so its last source commit is behind
    // the second parent. The merge has no diff against its first parent.
    const published = await git(source, "rev-parse", "HEAD");
    const previous = await git(output, "rev-parse", "main");
    await writeFile(join(source, "notes.md"), "Unrelated work");
    await git(source, "add", "notes.md");
    const secondParent = await commit("docs: add unrelated notes");
    await run("sync");
    expect(await git(output, "rev-parse", "main")).toBe(previous);
    await patch("downstream", "merged");
    await git(source, "add", "patches");
    const tree = await git(source, "write-tree");
    const side = await git(source, "commit-tree", tree, "-p", published + "^", "-m", "side");
    const merge = await git(
      source,
      "commit-tree",
      tree,
      "-p",
      side,
      "-p",
      secondParent,
      "-m",
      "merge",
    );
    await git(source, "update-ref", "HEAD", merge, secondParent);
    await run("backfill");
    expect(await git(output, "rev-parse", "main^")).toBe(previous);
    expect(await git(output, "show", "main:README.md")).toBe("# Read only\n\nmerged");
    expect(await git(output, "show", "-s", "--format=%B", "main")).toContain(
      "StackAnvil-Commit: " + merge,
    );
    await run("sync");
    await run("verify");
    const saved = await git(output, "rev-parse", "main");
    await writeFile(join(patches, "downstream/feature.patch"), "broken");
    await commit("fix: invalid patch");
    await expect(run("sync")).rejects.toBeDefined();
    expect(await git(output, "rev-parse", "main")).toBe(saved);
  } finally {
    await rm(source, { recursive: true, force: true });
  }
});
