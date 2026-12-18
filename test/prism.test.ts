import { expect, test } from "bun:test";
import { mkdtemp, readFile, readdir, rm } from "node:fs/promises";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { findPrismProcess, installStockPrism } from "../src/prism.ts";

const data = "/home/player/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher";
const game = (pid: number, instance: string) =>
  `${String(pid).padStart(6)} /usr/lib/jvm/java-25/bin/java -Duser.language=en -Xms512m -Xmx4096m -Djava.library.path=${data}/instances/${instance}/natives -cp /app/share/PrismLauncher/NewLaunch.jar:${data}/libraries/lwjgl.jar org.prismlauncher.EntryPoint`;

test("finds the game of an instance whose name is contained in another running instance's name", () => {
  const processes = [
    `  3900 prismlauncher --launch StackAnvil Integration 26.3`,
    game(4100, "Fabulously Optimized StackAnvil Integration 26.3"),
    game(4200, "StackAnvil Integration 26.3"),
    "",
  ].join("\n");
  expect(findPrismProcess(processes, "StackAnvil Integration 26.3")).toBe(4200);
  expect(findPrismProcess(processes, "Fabulously Optimized StackAnvil Integration 26.3")).toBe(4100);
  expect(findPrismProcess(processes.replace(game(4200, "StackAnvil Integration 26.3"), ""), "StackAnvil Integration 26.3")).toBeUndefined();
});

test("stock Prism starts without Fabric or the add-on and stays muted", async () => {
  const root = await mkdtemp(join(tmpdir(), "stock-prism-"));
  try {
    const instance = await installStockPrism(root, "vanilla", false);
    const pack = JSON.parse(await readFile(join(instance, "mmc-pack.json"), "utf8"));
    expect(pack.components.map((entry: { uid: string }) => entry.uid)).toEqual(["org.lwjgl3", "net.minecraft"]);
    expect(await readdir(join(instance, "minecraft"))).not.toContain("mods");
    const options = await readFile(join(instance, "minecraft", "options.txt"), "utf8");
    expect(options).toContain("soundCategory_master:0.0");
    expect(options).toContain("gamma:0.5");
  } finally {
    await rm(root, { recursive: true, force: true });
  }
});
