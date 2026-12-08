import { readFile } from "node:fs/promises";
import { join } from "node:path";
import { describe, expect, test } from "bun:test";
import JSON5 from "json5";

// The shadcn lint exceptions in .oxlintrc.json may only go down.
// Lower a number here when you remove an exception. See AGENTS.md, UI lint policy.
const baseline = {
  overrideFiles: 0,
  contractAllowances: 0,
  arbitraryValueAllowances: 0,
  disabledRules: 0,
  applyArbitraryValues: 0,
  applyRawColors: 0,
};

// Counts UI lint violations inside CSS `@apply` rules, which the shadcn lint
// rules cannot see. Arbitrary values are any class with `[...]`. Raw colors are
// Tailwind palette colors (`text-gray-500`) and arbitrary color literals
// (`bg-[#fff]`). Use theme tokens or `@utility` classes instead.

const palette =
  "slate|gray|zinc|neutral|stone|mauve|olive|mist|taupe|red|orange|amber|yellow|lime|green|emerald|teal|cyan|sky|blue|indigo|violet|purple|fuchsia|pink|rose";
const colorPrefix =
  "(?:bg|text|border(?:-[trblxyse])?|ring(?:-offset)?|outline|fill|stroke|from|via|to|accent|caret|decoration|placeholder|shadow|divide(?:-[xy])?)";
const rawColor = new RegExp(
  `^${colorPrefix}-(?:(?:${palette})-\\d{2,3}(?:/|$)|\\[(?:#|(?:rgba?|hsla?|oklch|oklab|lab|lch|color)\\())`,
  "u",
);

/** Drops variants such as `hover:` or `[&>svg]:` and the `!` and `-` markers. */
function utilityOf(token: string): string {
  let depth = 0;
  let start = 0;
  for (let index = 0; index < token.length; index++) {
    const char = token[index];
    if (char === "[" || char === "(") depth++;
    else if (char === "]" || char === ")") depth--;
    else if (char === ":" && depth === 0) start = index + 1;
  }
  return token.slice(start).replace(/^!/u, "").replace(/!$/u, "").replace(/^-/u, "");
}

interface ApplyViolations {
  /** Classes with an arbitrary value or variant, such as `p-[3px]`. */
  readonly applyArbitraryValues: number;
  /** Raw palette or literal colors, such as `text-gray-500` or `bg-[#fff]`. */
  readonly applyRawColors: number;
}

function countApplyViolations(stylesheets: readonly string[]): ApplyViolations {
  let applyArbitraryValues = 0;
  let applyRawColors = 0;
  for (const css of stylesheets) {
    const code = css.replaceAll(/\/\*[\s\S]*?\*\//gu, "");
    for (const match of code.matchAll(/@apply\s+([^;{}]+)/gu)) {
      for (const token of (match[1] ?? "").trim().split(/\s+/u)) {
        if (token.includes("[")) applyArbitraryValues++;
        if (rawColor.test(utilityOf(token))) applyRawColors++;
      }
    }
  }
  return { applyArbitraryValues, applyRawColors };
}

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
  const stylesheet = await readFile(join(import.meta.dir, "..", "site/src/styles/app.css"), "utf8");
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
    ...countApplyViolations([stylesheet]),
  }).toEqual(baseline);
});

describe("countApplyViolations", () => {
  test("accepts theme tokens, opacity modifiers and CSS variables", () => {
    const css = `
      body { @apply bg-background text-foreground/80 max-w-(--breakpoint-xl); }
      .link { @apply text-white/10 hover:underline md:px-4; }
    `;
    expect(countApplyViolations([css])).toEqual({ applyArbitraryValues: 0, applyRawColors: 0 });
  });

  test("counts arbitrary values and raw colors behind variants and markers", () => {
    const css = `
      .card {
        @apply rounded-[2rem] text-gray-500 hover:bg-slate-950/50 !border-red-500;
        @apply [&>svg]:size-4 bg-[#fff] shadow-[0_1px_rgb(0,0,0)];
      }
    `;
    expect(countApplyViolations([css])).toEqual({ applyArbitraryValues: 4, applyRawColors: 4 });
  });

  test("ignores classes outside @apply and in comments", () => {
    const css = `/* @apply text-gray-500; */ .x { color: red; } .p-\\[3px\\] { padding: 3px; }`;
    expect(countApplyViolations([css])).toEqual({ applyArbitraryValues: 0, applyRawColors: 0 });
  });
});
