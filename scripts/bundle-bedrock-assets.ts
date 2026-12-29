import { join } from "node:path";
import { bundleBedrockAssets } from "../libs/bedrock-assets/bun/index.ts";
import { print } from "../src/output.ts";

if (import.meta.main) {
  const [game, version] = process.argv.slice(2);
  if (!game || !version)
    throw new Error("Usage: bun scripts/bundle-bedrock-assets.ts <game-directory> <version>");
  const destination = join(
    import.meta.dir,
    "..",
    "assets",
    "bedrock",
    version,
    "assets",
    "viafabricplus-bedrock",
    "builtin",
  );
  print(await bundleBedrockAssets(game, version, destination));
}
