import { Effect, Schema } from "effect";
import { gitCommand, scratchEnvironment } from "./process.ts";

// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
class JavaHeaderError extends Schema.TaggedError<
  JavaHeaderError,
  { readonly brand: unique symbol }
>()("JavaHeaderError", {
  message: Schema.String,
}) {}

// Read the notice and package spacing from the pinned revision, including its copyright years.
const examples = new Map([
  [
    "viafabricplus-bedrock",
    "viafabricplus/src/main/java/com/viaversion/viafabricplus/bedrock/injection/mixin/features/misc/MixinInventoryScreen.java",
  ],
  ["viabedrock", "src/main/java/net/raphimc/viabedrock/ViaBedrock.java"],
  ["viaproxy", "src/main/java/net/raphimc/viaproxy/ViaProxy.java"],
]);

// Keep the notices from the original sources on these imported files.
const imported = new Set([
  "src/main/java/net/raphimc/viabedrock/api/util/BedrockSineTable.java",
  "src/main/java/net/raphimc/viabedrock/api/model/entity/ArmadilloEntity.java",
  "viafabricplus/src/main/java/com/viaversion/viafabricplus/bedrock/protocoltranslator/network/BedrockRakNetStatusProtocol.java",
]);

/** Checks new Java files in the exact tree being published, including staged conflict resolutions. */
export const checkJavaHeaders = Effect.fn("checkJavaHeaders")(function* (
  dir: string,
  base: string,
  project: string,
  staged = false,
) {
  const example = examples.get(project);
  if (!example) return undefined;
  const env = scratchEnvironment();
  const diff = yield* gitCommand(
    ["diff", "--diff-filter=A", ...(staged ? ["--cached", base] : [base, "HEAD"]), "--", "*.java"],
    dir,
    env,
  );
  if (!diff) return undefined;
  const source = yield* gitCommand(["show", `${base}:${example}`], dir, env);
  const message = headerError(diff, source, example);
  if (message) return yield* JavaHeaderError.make({ message });
  return undefined;
});

function headerError(diff: string, source: string, example: string): string | undefined {
  const split = source.indexOf(" *\n * This program is free software");
  const end = source.indexOf("\npackage ");
  if (split === -1 || end <= split) return `Cannot read the Java license header from ${example}`;
  const credits = source.slice(0, split);
  const license = source.slice(split, end + 1);
  for (const section of diff.split(/^diff --git /mu)) {
    if (!section) continue;
    const path = /^\+\+\+ b\/(.+\.java)$/mu.exec(section)?.[1];
    if (path && imported.has(path)) continue;
    const header = /^@@ [^\n]+\n((?:\+.*\n)*?)\+package /mu.exec(section)?.[1];
    const notice = header?.replaceAll(/^\+/gmu, "");
    // Additional attribution may appear between the project credits and the GPL terms.
    if (!notice?.startsWith(credits) || !notice.endsWith(license)) {
      return `${path ?? section.split("\n")[0]} must use the Java license header and package spacing from ${example}`;
    }
  }
  return undefined;
}
