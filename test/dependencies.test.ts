import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { expect, test } from "bun:test";
import { buildOrder, buildTargets, releaseProjects } from "../src/dependencies.ts";
import { required } from "../src/guards.ts";
import { fabricForPr, getTarget, getTargets } from "../src/model.ts";

test("dependent targets build after their patched dependencies", async () => {
  const stacks = await getTargets();
  const targets = buildTargets(stacks);
  const order = buildOrder(targets, "viafabricplus-bedrock");
  expect(stacks["viafabricplus-bedrock"]).toBeUndefined();
  expect(targets["viafabricplus-bedrock"]?.baseSha).toBe(stacks["viabedrock"]?.baseSha);
  expect(await releaseProjects()).toContain("viafabricplus-bedrock");
  expect(order.at(-1)).toBe("viafabricplus-bedrock");
  expect(order.slice(0, 2)).toEqual(["cubeconverter", "viabedrock"]);
  expect(buildOrder(await getTargets(), "cubeconverter")).toEqual(["cubeconverter"]);
  await expect(getTarget("cubeconverter")).rejects.toThrow(/Unknown target/);
  expect(order.indexOf("viabedrock")).toBeLessThan(order.indexOf("viafabricplus-bedrock"));
  expect(order).not.toContain("viafabricplus");
  const proxyOrder = buildOrder(await getTargets(), "viaproxy");
  expect(proxyOrder.at(-1)).toBe("viaproxy");
  expect(proxyOrder.indexOf("viabedrock")).toBeLessThan(proxyOrder.indexOf("viaproxy"));
});

test("dependency cycles and unknown targets stop the build", async () => {
  const targets = await getTargets();
  expect(() =>
    buildOrder(
      {
        ...targets,
        viabedrock: {
          ...required(targets["viabedrock"], "The viabedrock target"),
          dependsOn: ["viaproxy"],
        },
      },
      "all",
    ),
  ).toThrow(/Dependency cycle/);
  expect(() => buildOrder(targets, "missing")).toThrow(/Unknown target/);
});

test("inherited object members are unknown targets", async () => {
  const targets = await getTargets();
  expect(() => buildOrder(targets, "constructor")).toThrow("Unknown target constructor");
  expect(() => buildOrder(targets, "__proto__")).toThrow("Unknown target __proto__");
  await expect(getTarget("toString")).rejects.toThrow(/^Unknown target toString\./u);
});

test("only production changes in the Fabric module add its reviewers to a core PR", async () => {
  const target = await getTarget("viabedrock");
  const repository = await mkdtemp(join(tmpdir(), "stackanvil-pr-"));
  const directory = join(repository, "patches", "viabedrock", "upstreamable");
  const change = (path: string) => `diff --git a/${path} b/${path}
--- a/${path}
+++ b/${path}
@@ -1 +1 @@
-before
+after
`;
  try {
    await mkdir(directory, { recursive: true });
    const moduleFor = async (path: string) => {
      await writeFile(
        join(directory, "feature.patch"),
        change("src/main/Core.java") + change(path),
      );
      return fabricForPr("viabedrock", target, "feature.patch", repository);
    };
    expect(await moduleFor("viafabricplus/src/test/ScreenTest.java")).toBeUndefined();
    expect((await moduleFor("viafabricplus/src/main/Screen.java"))?.prAssignees).toContain(
      "florianreuth",
    );
  } finally {
    await rm(repository, { recursive: true, force: true });
  }
});
