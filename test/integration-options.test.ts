import { describe, expect, test } from "bun:test";
import { join } from "node:path";
import { integrationOptions } from "../src/integration/options.ts";

const repoRoot = join(import.meta.dir, "..");
const cliPath = join(repoRoot, "src", "integration", "cli.ts");

async function runIntegrationCli(args: string[], env: Record<string, string> = {}) {
  const child = Bun.spawn([process.execPath, cliPath, ...args], {
    cwd: repoRoot,
    stdout: "pipe",
    stderr: "pipe",
    env: { ...process.env, ...env },
  });
  const [stdout, stderr] = await Promise.all([
    new Response(child.stdout).text(),
    new Response(child.stderr).text(),
  ]);
  return { exitCode: await child.exited, output: `${stdout}\n${stderr}` };
}

describe("integration argument validation before build or service startup", () => {
  test("rejects unknown options, positional arguments, and missing values", () => {
    for (const args of [
      ["--reuse-buid"],
      ["java-bedrock"],
      ["--route"],
      ["--gameplay-cases", "--plain-only"],
    ]) {
      expect(() => integrationOptions(args)).toThrow();
    }
  });

  test("keeps option values separate from flags", () => {
    const options = integrationOptions([
      "--route=java-bedrock",
      "--gameplay-cases",
      "chest-transfer",
      "--reuse-build",
      "--plain-only",
    ]);
    expect(options.route).toBe("java-bedrock");
    expect(options["gameplay-cases"]).toBe("chest-transfer");
    expect(options["reuse-build"]).toBe(true);
    expect(options["plain-only"]).toBe(true);
    expect(options["entity-probe"]).toBeUndefined();
  });

  test("recognizes both help forms", () => {
    for (const args of [["--help"], ["-h"]]) {
      expect(integrationOptions(args).help).toBe(true);
    }
  });
});

describe("integration probes report conflicts before building", () => {
  for (const args of [
    ["--route", "java-java", "--stock", "bedrock"],
    ["--route", "java-bedrock", "--stock", "native"],
    ["--route", "java-bedrock", "--presentation-probe", "--resource-pack-probe"],
  ]) {
    test(`rejects ${args.join(" ")} before creating a private instance`, async () => {
      const result = await runIntegrationCli(args, { STACKANVIL_USE_DESKTOP: "1" });
      expect(result.exitCode).toBe(1);
      expect(result.output).toMatch(/Use --stock|Run the lighting scene separately/u);
      expect(result.output).not.toContain("Private logs:");
    });
  }

  for (const probe of ["--entity-probe", "--resource-pack-probe"]) {
    test(`rejects ${probe} with --modpack-only --shaders`, async () => {
      const { exitCode, output } = await runIntegrationCli(
        [
          "--route",
          "java-bedrock",
          "--modpack-only",
          "--shaders",
          "--gameplay-probe",
          probe,
        ],
        { STACKANVIL_USE_DESKTOP: "1" },
      );
      expect(exitCode).toBe(1);
      expect(output).toContain(
        `Option conflict: ${probe} cannot run with --modpack-only --shaders`,
      );
      expect(output).not.toContain("Private logs:");
    });
  }

  test("keeps the modpack shader gameplay probe supported", async () => {
    const { exitCode, output } = await runIntegrationCli(
      ["--route", "java-bedrock", "--modpack-only", "--shaders", "--gameplay-probe"],
      { STACKANVIL_USE_DESKTOP: "1" },
    );
    expect(exitCode).toBe(1);
    expect(output).toContain("private display");
    expect(output).not.toContain("Option conflict");
    expect(output).not.toContain("Private logs:");
  });
});
