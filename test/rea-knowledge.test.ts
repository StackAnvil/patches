import { afterEach, expect, test } from "bun:test";
import { createHash } from "node:crypto";
import { chmod, mkdir, mkdtemp, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { Effect } from "effect";
import {
  applyReaNames,
  checkpointDirectory,
  decompileReaWhole,
  findReaAddress,
  findReaText,
  importReaArtifact,
  knownNames,
  readReaNotes,
  validateWholeEvidence,
  writeReaNote,
} from "../src/rea.ts";
import { expectRejection } from "./helpers/expect-rejection.ts";

const directories: string[] = [];
afterEach(async () => {
  for (const directory of directories.splice(0))
    await rm(directory, { recursive: true, force: true });
});

async function workspace() {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-rea-knowledge-"));
  directories.push(directory);
  return directory;
}

async function target(directory: string) {
  const bytes = Buffer.from("fixture executable");
  const source = join(directory, "game.exe");
  await writeFile(source, bytes);
  const sha256 = createHash("sha256").update(bytes).digest("hex");
  const home = join(directory, "rea");
  const manifest = join(directory, "checkout", "current.json");
  const selected = await Effect.runPromise(
    importReaArtifact({ source, sha256, version: "1.2.3", store: home, selection: manifest }),
  );
  return { sha256, home, manifest, path: selected.artifact.path };
}

/** A REA stand-in that logs its arguments and checkpoint setting, then prints fixed Evidence. */
async function provider(directory: string, evidence: unknown) {
  const path = join(directory, "rea-fixture");
  const log = join(directory, "calls.jsonl");
  await writeFile(
    path,
    [
      "#!/usr/bin/env bun",
      'import { appendFileSync } from "node:fs";',
      `appendFileSync(${JSON.stringify(log)}, JSON.stringify({ args: process.argv.slice(2), checkpoint: process.env.REA_GHIDRA_CHECKPOINT_DIR, tmpdir: process.env.TMPDIR }) + "\\n");`,
      `console.log(${JSON.stringify(JSON.stringify(evidence))});`,
    ].join("\n"),
  );
  await chmod(path, 0o700);
  return {
    path,
    calls: async () =>
      (await readFile(log, "utf8").catch(() => ""))
        .split("\n")
        .filter(Boolean)
        .map(
          (line) => JSON.parse(line) as { args: string[]; checkpoint?: string; tmpdir?: string },
        ),
  };
}

/** Run with the REA stand-in and a private temporary directory for whole-program runs. */
async function withCli<T>(path: string, run: () => Promise<T>): Promise<T> {
  const old = { cli: process.env["REA_CLI"], tmp: process.env["STACKANVIL_REA_TMPDIR"] };
  process.env["REA_CLI"] = path;
  process.env["STACKANVIL_REA_TMPDIR"] = join(dirname(path), "ghidra-tmp");
  try {
    return await run();
  } finally {
    if (old.cli === undefined) delete process.env["REA_CLI"];
    else process.env["REA_CLI"] = old.cli;
    if (old.tmp === undefined) delete process.env["STACKANVIL_REA_TMPDIR"];
    else process.env["STACKANVIL_REA_TMPDIR"] = old.tmp;
  }
}

function wholeEvidence(sha256: string) {
  return {
    evidence_id: "ev_whole",
    operation: "analyze_function",
    predicate_type: "rea.analysis",
    subject: { identity: { sha256 } },
    analysis_profile: { digest: "whole-profile" },
    normalized_result: {
      procedure: {
        address: "0x140001000",
        body: {
          ranges: [
            { start: "0x140001000", end: "0x14000101f" },
            { start: "0x140003000", end: "0x14000300f" },
          ],
        },
      },
      pseudocode: "void measureLine(void)\n{\n  FUN_140002000();\n  func_0x000140009000();\n}\n",
    },
  };
}

test("notes merge by version and address and keep names usable as Ghidra symbols", async () => {
  const path = join(await workspace(), "rea-notes.json");
  expect(await readReaNotes(path)).toEqual([]);
  await writeReaNote(
    { version: "1.2.3", va: "140002000", summary: "Glyph advance", source: "docs/a.md" },
    path,
  );
  await writeReaNote({ version: "1.2.3", va: "0x140001000", summary: "Line measure" }, path);
  const named = await writeReaNote(
    { version: "1.2.3", va: "0x140002000", name: "Font::glyphAdvance", source: "docs/b.md" },
    path,
  );
  expect(named).toEqual({
    version: "1.2.3",
    va: "0x140002000",
    name: "Font::glyphAdvance",
    summary: "Glyph advance",
    sources: ["docs/a.md", "docs/b.md"],
  });
  // Sorted by version, then numeric address.
  expect((await readReaNotes(path)).map((note) => note.va)).toEqual(["0x140001000", "0x140002000"]);
  await expectRejection(
    writeReaNote({ version: "1.2.3", va: "0x140001000", name: "two words" }, path),
    "Names may use",
  );
  await expectRejection(writeReaNote({ version: "1.2.3", va: "0x140005000" }, path), "--summary");
});

test("known names list only notes for the same version that the pseudocode cites", () => {
  const notes = [
    { version: "1.2.3", va: "0x140002000", name: "glyphAdvance", summary: "Advance" },
    { version: "1.2.3", va: "0x140009000", summary: "Unnamed callee" },
    { version: "1.2.3", va: "0x140007000", name: "unrelated", summary: "Not cited" },
    { version: "9.9.9", va: "0x140002000", name: "otherBuild", summary: "Other build" },
  ];
  expect(knownNames(wholeEvidence("a").normalized_result.pseudocode, notes, "1.2.3")).toEqual([
    { va: "0x140002000", name: "glyphAdvance", summary: "Advance" },
    { va: "0x140009000", summary: "Unnamed callee" },
  ]);
});

test("whole-program Evidence must describe the artifact and contain the requested address", () => {
  const sha256 = "a".repeat(64);
  expect(validateWholeEvidence(wholeEvidence(sha256), sha256, "140003008")).toEqual({
    id: "ev_whole",
    profile: "whole-profile",
    procedureAddress: "0x140001000",
    // The stored span ends with the entry's range, not the far cold chunk.
    endExclusive: "0x140001020",
    ranges: [
      { start: "0x140001000", endExclusive: "0x140001020" },
      { start: "0x140003000", endExclusive: "0x140003010" },
    ],
  });
  expect(() => validateWholeEvidence(wholeEvidence(sha256), sha256, "0x140002000")).toThrow(
    "does not contain",
  );
  expect(() => validateWholeEvidence(wholeEvidence(sha256), "b".repeat(64), "0x140001000")).toThrow(
    "selected artifact",
  );
});

test("find reports notes, cited findings and stored pseudocode for an address or text", async () => {
  const directory = await workspace();
  const docs = join(directory, "docs");
  await mkdir(docs);
  await writeFile(
    join(docs, "audit.md"),
    [
      "Native sums glyph advances in the line measure (`0x140001000-0x14000101f`).",
      "The quad emitter at 0x140005000 draws pens.",
      "No address on this line mentions the line measure.",
    ].join("\n"),
  );
  const notes = join(directory, "rea-notes.json");
  await writeReaNote(
    { version: "1.2.3", va: "0x140001000", name: "measureLine", summary: "Line measure" },
    notes,
  );
  await writeReaNote({ version: "0.0.1", va: "0x140001000", summary: "Older build" }, notes);
  const analyses = join(directory, "analyses");
  const run = join(analyses, "run");
  await mkdir(run, { recursive: true });
  await writeFile(
    join(run, "result.json"),
    JSON.stringify({
      id: "ev_slice",
      slice: {
        sourceSha256: "a".repeat(64),
        procedureAddress: "0x140001000",
        endExclusive: "0x140001020",
        scope: "One contiguous AMD64 RUNTIME_FUNCTION",
      },
    }),
  );
  await writeFile(join(run, "pseudocode.c"), "/* header */\n  fVar1 = ceilf(sum * scale);\n");

  const byAddress = await findReaAddress({
    address: "0x140001010",
    version: "1.2.3",
    analyses,
    notes,
    roots: [docs],
  });
  expect(byAddress.analyses.map((entry) => entry.evidenceId)).toEqual(["ev_slice"]);
  expect(byAddress.notes.map((note) => note.summary)).toEqual(["Line measure"]);
  expect(byAddress.mentions).toHaveLength(1);
  expect(byAddress.mentions[0]?.line).toBe(1);

  // Without a stored run, only the exact address matches.
  const unknown = await findReaAddress({
    address: "140005000",
    version: "1.2.3",
    analyses,
    notes,
    roots: [docs],
  });
  expect(unknown.mentions.map((mention) => mention.line)).toEqual([2]);

  const byText = await findReaText({
    text: "CEILF",
    version: "1.2.3",
    analyses,
    notes,
    roots: [docs],
  });
  expect(byText.pseudocode.map((entry) => entry.text)).toEqual(["fVar1 = ceilf(sum * scale);"]);
  const measure = await findReaText({
    text: "line measure",
    version: "1.2.3",
    analyses,
    notes,
    roots: [docs],
  });
  expect(measure.notes.map((note) => note.name)).toEqual(["measureLine"]);
  // The line without an address is not a cited finding.
  expect(measure.mentions.map((mention) => mention.line)).toEqual([1]);
});

test("whole-program decompile uses the private checkpoint and reuses covering runs", async () => {
  const directory = await workspace();
  const t = await target(directory);
  const rea = await provider(directory, wholeEvidence(t.sha256));
  await withCli(rea.path, async () => {
    const first = await Effect.runPromise(
      decompileReaWhole({ address: "0x140003004", target: t.manifest, home: t.home }),
    );
    expect(first.reused).toBe(false);
    const reused = await Effect.runPromise(
      decompileReaWhole({ address: "140001010", target: t.manifest, home: t.home }),
    );
    expect(reused).toMatchObject({ reused: true, directory: first.directory });
    // An address between the entry range and the cold chunk is not reused, so REA runs again.
    await expectRejection(
      Effect.runPromise(
        decompileReaWhole({ address: "0x140002000", target: t.manifest, home: t.home }),
      ),
      "Invalid REA Evidence",
    );
  });
  const calls = await rea.calls();
  expect(calls).toHaveLength(2);
  expect(calls[0]?.args.slice(0, 3)).toEqual(["function", t.path, "0x140003004"]);
  expect(calls[0]?.args).toContain("complete");
  expect(calls[0]?.checkpoint).toBe(checkpointDirectory(t.home));
  // Ghidra projects stay out of the default temporary directory.
  expect(calls[0]?.tmpdir).toBe(join(directory, "ghidra-tmp"));
});

test("names sends each new or changed note name to the checkpoint once", async () => {
  const directory = await workspace();
  const t = await target(directory);
  const notes = join(directory, "rea-notes.json");
  await writeReaNote({ version: "1.2.3", va: "0x140001000", name: "first", summary: "A" }, notes);
  await writeReaNote({ version: "1.2.3", va: "0x140002000", summary: "Unnamed" }, notes);
  await writeReaNote({ version: "0.0.1", va: "0x140003000", name: "other", summary: "B" }, notes);
  const rea = await provider(directory, { evidence_id: "ev_named" });
  await withCli(rea.path, async () => {
    const options = { target: t.manifest, home: t.home, notes };
    expect(await Effect.runPromise(applyReaNames(options))).toEqual({
      applied: [{ va: "0x140001000", name: "first", evidence: "ev_named" }],
      unchanged: 0,
    });
    expect((await Effect.runPromise(applyReaNames(options))).applied).toEqual([]);
    await writeReaNote({ version: "1.2.3", va: "0x140001000", name: "renamed" }, notes);
    expect((await Effect.runPromise(applyReaNames(options))).applied).toHaveLength(1);
  });
  const calls = await rea.calls();
  expect(calls.map((call) => call.args.slice(0, 5))).toEqual([
    ["annotate-native-function", t.path, "0x140001000", "--name", "first"],
    ["annotate-native-function", t.path, "0x140001000", "--name", "renamed"],
  ]);
  // REA 7.0.0 annotate-native-function fails with "Unknown flag: --detail".
  for (const call of calls) expect(call.args).not.toContain("--detail");
  expect(calls.every((call) => call.checkpoint === checkpointDirectory(t.home))).toBe(true);
});
