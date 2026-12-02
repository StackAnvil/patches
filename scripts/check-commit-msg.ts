import { readFileSync } from "node:fs";

const conventionalCommit =
  /^(?:Merge |Revert "|fixup! |squash! |amend! |(?:feat|fix|docs|refactor|test|chore|ci|build|perf|style|revert)(?:\([^()\s]+\))?!?: [^\s].*$)/u;

const file = process.argv[2];
const subject = file ? (readFileSync(file, "utf8").split(/\r?\n/u)[0] ?? "") : "";
if (!file || !conventionalCommit.test(subject)) {
  process.stderr.write(
    "Use a Conventional Commit subject, for example: fix(capture): handle missing files\n",
  );
  process.exitCode = 1;
}
