import { existsSync } from "node:fs";
import { parseArgs } from "node:util";
import { isOneOf } from "../src/guards.ts";
import { print } from "../src/output.ts";
import {
  installOreUiShaper,
  oreUiShaperDirectory,
  oreUiShaperPlatforms,
  selectOreUiShapers,
  verifyOreUiShaper,
} from "../src/oreui-shaper.ts";

const usage = [
  "Usage:",
  "  bun run shaper install [--output <directory>]",
  "  bun run shaper verify [<installed-resources>] [<platform-architecture>]",
].join("\n");

if (import.meta.main) {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: { output: { type: "string" } },
  });
  const [action, ...rest] = positionals;
  if (action === "install" && rest.length === 0) {
    const directory = values.output ?? oreUiShaperDirectory();
    if (!existsSync(directory)) await installOreUiShaper(directory);
    await selectOreUiShapers(directory, undefined, { all: true });
    print(`Verified OreUI engines in ${directory}`);
  } else if (action === "verify" && !values.output && rest.length <= 2) {
    const [directory = oreUiShaperDirectory(), requested] = rest;
    if (requested === undefined)
      await selectOreUiShapers(directory, undefined, {
        all: true,
      });
    else if (isOneOf(oreUiShaperPlatforms, requested))
      await verifyOreUiShaper(directory, requested);
    else throw new Error(usage);
    print("OreUI shaper resources verified");
  } else {
    throw new Error(usage);
  }
}
