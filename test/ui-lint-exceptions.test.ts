import { readFile } from "node:fs/promises";
import { join } from "node:path";
import { expect, test } from "bun:test";
import JSON5 from "json5";

// The shadcn lint exceptions in .oxlintrc.json may only go down.
// Lower a number here when you remove an exception. See AGENTS.md, UI lint policy.
const baseline = {
  overrideFiles: 0,
  contractAllowances: 0,
  arbitraryValueAllowances: 0,
  disabledRules: 0,
};

const requiredRules = [
  "shadcn/no-restyle",
  "shadcn/no-raw-colors",
  "shadcn/no-arbitrary-values",
  "shadcn/no-inline-styles",
  "shadcn/no-unknown-classes",
  "shadcn/require-static-classes",
];

type Rules = Record<string, unknown>;
interface Override {
  files: string[];
  rules?: Rules;
}

const options = (entry: unknown): Record<string, unknown> =>
  Array.isArray(entry) && typeof entry[1] === "object" && entry[1] !== null ? entry[1] : {};
const length = (value: unknown) => (Array.isArray(value) ? value.length : 0);

test("shadcn lint exceptions do not grow", async () => {
  const config: { overrides: Override[] } = JSON5.parse(
    await readFile(join(import.meta.dir, "..", ".oxlintrc.json"), "utf8"),
  );
  const site = config.overrides.find(
    (override) => override.files.length === 1 && override.files[0] === "site/**",
  );
  const rules = site?.rules ?? {};
  const restyle = options(rules["shadcn/no-restyle"]);
  const contracts = Array.isArray(restyle["contracts"])
    ? (restyle["contracts"] as Record<string, unknown>[])
    : [];

  expect({
    overrideFiles: config.overrides
      .filter(
        (override) =>
          override !== site &&
          Object.keys(override.rules ?? {}).some((rule) => rule.startsWith("shadcn/")),
      )
      .reduce((total, override) => total + override.files.length, 0),
    // The default `allow: ["layout"]` is not an exception.
    contractAllowances:
      Math.max(0, length(restyle["allow"]) - 1) +
      contracts.reduce((total, contract) => total + length(contract["allow"]), 0),
    arbitraryValueAllowances: length(options(rules["shadcn/no-arbitrary-values"])["allow"]),
    disabledRules: requiredRules.filter((rule) => {
      const entry = rules[rule];
      return (Array.isArray(entry) ? entry[0] : entry) !== "error";
    }).length,
  }).toEqual(baseline);
});
