import { print, printError } from "../src/output.ts";
import { Effect } from "effect";
import { command } from "../src/process.ts";
import { root } from "../src/model.ts";

const gradle = Effect.fn("libs.gradle")(function* (...args: string[]) {
  const output = yield* command(
    "bash",
    ["libs/bedrock-bom/gradlew", "-p", "libs", "--max-workers=5", ...args],
    root,
  );
  print(output);
});

const action = process.argv[2];
if (action === "check") {
  await Effect.runPromise(
    Effect.gen(function* () {
      yield* gradle(
        "-Paggregate",
        "-PstableLibraries",
        "-I",
        `${root}/libs/standalone.gradle`,
        "stageAll",
        "releaseManifest",
      );
      yield* gradle("check", "libraryDocumentation", "binaryCompatibility");
      yield* gradle("-PpomOnly", "check", "--rerun-tasks");
    }),
  );
} else if (action === "versions") {
  await Effect.runPromise(gradle("releaseManifest"));
} else {
  printError("Usage: bun run libs <check|versions>");
  process.exitCode = 1;
}
