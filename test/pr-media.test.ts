import { expect, test } from "bun:test";
import { comparisonMarkdown, hasComparison } from "../src/pr-media.ts";
import { renderPrBody } from "../src/pr.ts";

const before = "https://github.com/user-attachments/assets/00000000-0000-4000-8000-000000000001";
const after = "https://github.com/user-attachments/assets/00000000-0000-4000-8000-000000000002";

test("paired screenshots keep their captions and replace boilerplate without losing CI links", () => {
  const block = comparisonMarkdown(before, after, false).replace("![Before]", "![Blank label]");
  expect(block).toContain(`| ![Blank label](${before}) | ![After](${after}) |`);
  const summary = `Show the selected player's gamertag.\n\n${block}`;
  const body = renderPrBody("viafabricplus-bedrock", "Internal rationale", summary, {
    runId: "42",
  });
  expect(body.startsWith(summary)).toBe(true);
  expect(body).not.toContain("Internal rationale");
  expect(body).toContain("/actions/runs/42");
});

test("video URLs occupy separate paragraphs for GitHub playback", () => {
  const block = comparisonMarkdown(before, after, true);
  expect(block).toBe(`### Before\n\n${before}\n\n### After\n\n${after}`);
  expect(hasComparison(block.replaceAll("\n", "\r\n"))).toBe(true);
});

test("unpaired, duplicate, private and placeholder links cannot satisfy the PR comparison", () => {
  for (const video of [false, true]) {
    const block = comparisonMarkdown(before, after, video);
    for (const replacement of [
      "",
      before,
      "./after.png",
      "https://github.com/user-attachments/assets/TODO",
    ]) {
      expect(hasComparison(block.replace(after, replacement))).toBe(false);
    }
    expect(hasComparison(`\`\`\`md\n${block}\n\`\`\``)).toBe(false);
    expect(hasComparison(`<!--\n${block}\n-->`)).toBe(false);
  }
});
