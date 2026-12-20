import { extname } from "node:path";
import { lintSource } from "@secretlint/core";
import { creator } from "@secretlint/secretlint-rule-preset-recommend";
import { Effect } from "effect";
import { gitCommand } from "../src/process.ts";
import { printError } from "../src/output.ts";

export async function stagedSecrets(directory: string): Promise<string[]> {
  const git = (args: string[]) =>
    Effect.runPromise(gitCommand(args, directory, process.env, false));
  // Disable rename detection so each NUL-delimited record contains exactly one path.
  const changes = await git([
    "diff",
    "--cached",
    "--numstat",
    "-z",
    "--no-renames",
    "--ignore-submodules=all",
    "--diff-filter=AMT",
    "--no-textconv",
    "--no-ext-diff",
  ]);
  const findings: string[] = [];
  for (const record of changes.split("\0")) {
    if (!record || record.startsWith("-\t")) continue;
    const filePath = record.split("\t").slice(2).join("\t");
    const content = await git(["cat-file", "blob", `:${filePath}`]);
    const result = await lintSource({
      source: { content, filePath, ext: extname(filePath), contentType: "text" },
      options: { maskSecrets: true, config: { rules: [{ id: creator.meta.id, rule: creator }] } },
    });
    for (const message of result.messages)
      findings.push(`${filePath}:${message.loc.start.line} possible secret (${message.ruleId})`);
  }
  return findings;
}

if (import.meta.main) {
  const findings = await stagedSecrets(process.cwd());
  for (const finding of findings) printError(finding);
  if (findings.length > 0) process.exitCode = 1;
}
