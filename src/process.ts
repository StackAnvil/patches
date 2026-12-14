import { execFile } from "node:child_process";
import { promisify } from "node:util";
import { Effect, Record, Schema } from "effect";
import { stringProperty } from "./guards.ts";

/** Runs a program without a shell and resolves with its standard output and error. */
// oxlint-disable-next-line typescript/strict-void-return -- promisify selects execFile's custom promise overload, so the callback form's ChildProcess result is never used.
export const execFileAsync = promisify(execFile);

/** A child process failed. The message includes its captured output. */
// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
class CommandError extends Schema.TaggedError<CommandError, { readonly brand: unique symbol }>()(
  "CommandError",
  {
    message: Schema.String,
    cause: Schema.Unknown,
  },
) {}

export const command = Effect.fn("command")(function* (
  program: string,
  args: string[],
  cwd: string,
  env: NodeJS.ProcessEnv = process.env,
  trimOutput: boolean = true,
) {
  return yield* Effect.tryPromise({
    try: async (signal) => {
      const { stdout, stderr } = await execFileAsync(program, args, {
        cwd,
        encoding: "utf8",
        maxBuffer: 64 * 1024 * 1024,
        env: { ...env, GIT_TERMINAL_PROMPT: "0" },
        signal,
      });
      if (stderr.trim()) process.stderr.write(stderr);
      return trimOutput ? stdout.trimEnd() : stdout;
    },
    catch: (cause) => {
      const output = [stringProperty(cause, "stdout"), stringProperty(cause, "stderr")]
        .filter((value) => value?.trim())
        .join("\n");
      const message = cause instanceof Error ? cause.message : String(cause);
      return CommandError.make({
        message: `${program} ${args.join(" ")} failed: ${output || message}`,
        cause,
      });
    },
  });
});

/**
 * Git for Windows keeps the legacy 260-character path limit unless `core.longpaths` is
 * enabled. Pinned upstream trees contain generated paths past that limit, so the option
 * must come before the subcommand on every clone, checkout, apply, and push.
 */
export function gitCommand(
  args: string[],
  cwd: string,
  env: NodeJS.ProcessEnv = process.env,
  trimOutput: boolean = true,
) {
  const longPaths = process.platform === "win32" ? ["-c", "core.longpaths=true"] : [];
  return command("git", [...longPaths, ...args], cwd, env, trimOutput);
}

export function git(args: string[], cwd: string) {
  return gitCommand(args, cwd);
}

export function gh(args: string[], cwd: string) {
  return command("gh", args, cwd);
}

// Git exports these to hooks. They would point commands for another repository at the one being pushed.
const repositoryVariables = new Set([
  "GIT_DIR",
  "GIT_WORK_TREE",
  "GIT_INDEX_FILE",
  "GIT_OBJECT_DIRECTORY",
  "GIT_ALTERNATE_OBJECT_DIRECTORIES",
  "GIT_COMMON_DIR",
  "GIT_PREFIX",
]);

/** The environment without the repository variables that Git sets for hooks. */
export function scratchEnvironment(): NodeJS.ProcessEnv {
  return Record.fromEntries(
    Record.toEntries(process.env).filter(([name]) => !repositoryVariables.has(name)),
  );
}
