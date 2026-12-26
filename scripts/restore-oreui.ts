import { mkdir, readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import {
  oreUiShaperPlatforms,
  oreUiShaperResource,
  verifyOreUiShaper,
} from "../src/oreui-shaper.ts";
import { zipEntries } from "../src/zip.ts";

/** Extract only known engine files. Never use a path supplied by a manifest. */
export async function restoreOreUi(artifact: string, directory: string): Promise<void> {
  const entries = zipEntries(await readFile(artifact));
  const libraries = {
    windows: "stackanvil_oreui_harfbuzz.dll",
    macos: "libstackanvil_oreui_harfbuzz.dylib",
    linux: "libstackanvil_oreui_harfbuzz.so",
  };
  for (const target of oreUiShaperPlatforms) {
    const resource = `${oreUiShaperResource}/${target}`;
    const library = target.startsWith("windows-")
      ? libraries.windows
      : target.startsWith("macos-")
        ? libraries.macos
        : libraries.linux;
    await mkdir(join(directory, resource), { recursive: true });
    for (const file of ["manifest.json", "COPYING", library]) {
      const name = `${resource}/${file}`;
      const read = entries.get(name);
      if (!read) throw new Error(`Missing released resource: ${name}`);
      await writeFile(join(directory, name), read(16 * 1024 * 1024), { flag: "wx" });
    }
    await verifyOreUiShaper(directory, target);
  }
}

if (import.meta.main) {
  const [artifact, directory] = process.argv.slice(2);
  if (!artifact || !directory) throw new Error("Expected an add-on JAR and output directory");
  await restoreOreUi(artifact, directory);
}
