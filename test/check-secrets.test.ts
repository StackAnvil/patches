import { expect, test } from "bun:test";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { Effect } from "effect";
import { stagedSecrets } from "../scripts/check-secrets.ts";
import { gitCommand, scratchEnvironment } from "../src/process.ts";

test("secret detection checks the index and reports the location without exposing the token", async () => {
  await mkdir(".stackanvil", { recursive: true });
  const dir = await mkdtemp(join(".stackanvil", "secrets-"));
  const git = (args: string[]) => Effect.runPromise(gitCommand(args, dir, scratchEnvironment()));
  try {
    await git(["init", "-q"]);
    const token = "ghp_" + "abc123".repeat(6);
    const file = join(dir, "a file.patch");
    await writeFile(file, "header\n+" + token);
    await git(["add", "."]);
    await writeFile(file, "safe");
    const findings = await stagedSecrets(dir);
    expect(findings).toHaveLength(1);
    expect(findings[0]).toContain("a file.patch:2");
    expect(findings[0]).not.toContain(token);
    await git(["add", "."]);
    await writeFile(file, token);
    expect(await stagedSecrets(dir)).toEqual([]);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }
});
