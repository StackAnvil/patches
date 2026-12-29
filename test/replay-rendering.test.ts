import { expect, test } from "bun:test";
import { mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { gzipSync } from "node:zlib";
import { replayJavaLog } from "../src/replay/cli.ts";
import { clientSessionFailed, nativeSessionEnded, verifyRendering, type RenderAudit, type SceneFeatures } from "../src/replay/verification.ts";

const expected: SceneFeatures = { skinUpdates: 3, geometrySkinUpdates: 3, localGeometrySkinUpdates: 1, skinTextures: ["64x64:abc", "128x128:def"], fullSkinRecords: { abc: 2, def: 1 }, customActorIdentifiers: ["probe:dragon"] };
const actual: RenderAudit = { installedSkins: 3, installedGeometrySkins: 3, rejectedSkins: 0, nativePlayerRendererSelections: 2, nativePlayerRenderFrames: 4, nativeOtherPlayerRenderFrames: 5, thirdPersonScene: true, skinTextures: [...expected.skinTextures], fullSkinRecords: { ...expected.fullSkinRecords }, actorIdentifiers: ["probe:dragon"], evaluatedModels: ["geometry.dragon:dragon"], nativeCustomActorResolvedModels: 2, nativeCustomActorRenderFrames: 3 };
test("validates native installation independently of transport and ignores duplicate identical skins", () => {
  expect(verifyRendering(expected, actual, "", true)).toEqual([]);
  expect(verifyRendering(expected, { ...actual, skinTextures: ["64x64:abc", "128x128:changed"] }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, installedSkins: 2 }, "", true)).toHaveLength(1);
});
test("detects changed skin metadata with identical pixels and installation counts", () => {
  expect(verifyRendering(expected, { ...actual, fullSkinRecords: { abc: 2, changed: 1 } }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, fullSkinRecords: { ...actual.fullSkinRecords, extra: 1 } }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, fullSkinRecords: { abc: 1, def: 2 } }, "", true)).toHaveLength(1);
});
test("detects dropped actors, generic player rendering, and malformed assets", () => {
  expect(verifyRendering(expected, { ...actual, actorIdentifiers: [], evaluatedModels: [], nativePlayerRendererSelections: 0 }, "", true)).toHaveLength(3);
  expect(verifyRendering(expected, actual, "Couldn't parse item model: Empty case list\nFailed to handle packet", true)).toHaveLength(2);
  expect(verifyRendering(expected, undefined, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, actual, "Selected unresolved custom item icon example:missing/0: missing texture textures/missing", true)).toHaveLength(1);
  expect(verifyRendering(expected, actual, "Missing texture references in model viabedrock:block/custom/slot_1:\n    particle", true)).toHaveLength(1);
});
test("requires an actual third-person local-avatar submission rather than selection alone", () => {
  expect(verifyRendering(expected, { ...actual, nativePlayerRenderFrames: 0 }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, thirdPersonScene: false }, "", true)).toHaveLength(1);
});
test("keeps unadvertised actors separate from failures to render advertised assets", () => {
  const recorded = { ...expected, unregisteredActorIdentifiers: ["probe:unregistered"] };
  expect(verifyRendering(recorded, actual, "Unknown bedrock entity type: probe:unregistered", true)).toEqual([]);
  expect(verifyRendering(recorded, actual, "Unknown bedrock entity type: probe:dragon", true)).toHaveLength(1);
  expect(verifyRendering(recorded, { ...actual, actorIdentifiers: [...actual.actorIdentifiers, "probe:unregistered"] }, "", true)).toHaveLength(1);
});

test("rejects costume and animation errors even when native skin installation succeeds", () => {
  for (const warning of [
    "Could not evaluate the server's player render controllers",
    "Could not load the server's player animation graph",
    "Could not load classic skin animations",
    "Failed to load model viabedrock:models/entities/probe/invisible.json",
  ]) {
    expect(verifyRendering(expected, actual, warning, true)).toHaveLength(1);
  }
});

test("requires actual native custom actor model resolution and draw submission", () => {
  expect(verifyRendering(expected, { ...actual, nativeCustomActorResolvedModels: 0 }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, nativeCustomActorRenderFrames: 0 }, "", true)).toHaveLength(1);
});


test("fails a crashed replay even if appearance updates completed", () => {
  for (const crash of ["Unreported exception thrown!", "Reported exception thrown!", "A fatal error has been detected by the Java Runtime Environment", "handlerAdded() has thrown"]) {
    expect(verifyRendering(expected, actual, crash, true)).toHaveLength(1);
  }
});


test("requires remote native submissions when the recording omits local-player geometry", () => {
  const remoteOnly = { ...expected, localGeometrySkinUpdates: 0 };
  const remoteDraw = { ...actual, nativePlayerRenderFrames: 0, thirdPersonScene: false };
  expect(verifyRendering(remoteOnly, remoteDraw, "", true)).toEqual([]);
  expect(verifyRendering(remoteOnly, { ...remoteDraw, nativeOtherPlayerRenderFrames: 0 }, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, remoteDraw, "", true)).toHaveLength(1);
  expect(verifyRendering(expected, { ...actual, nativeOtherPlayerRenderFrames: 0 }, "", true)).toHaveLength(1);
});

test("uses required proxy controller observations independently of client drawable models", () => {
  const audit = { schema: 1, transformed: true, identifiers: { [expected.customActorIdentifiers[0]!]: 2 }, failures: [] };
  const drawableOnly = { ...actual, actorIdentifiers: [] };
  expect(verifyRendering(expected, drawableOnly, "", true, { required: true, audit })).toEqual([]);
  expect(verifyRendering(expected, actual, "", true, { required: true })).not.toHaveLength(0);
  for (const invalid of [
    { ...audit, transformed: false },
    { ...audit, failures: [new Error("observer failure").toString()] },
    { ...audit, identifiers: {} },
    { ...audit, identifiers: { [expected.customActorIdentifiers[0]!]: 0 } },
  ]) expect(verifyRendering(expected, actual, "", true, { required: true, audit: invalid })).not.toHaveLength(0);
  expect(verifyRendering(expected, { ...drawableOnly, nativeCustomActorRenderFrames: 0 }, "", true, { required: true, audit })).not.toHaveLength(0);
  expect(verifyRendering(expected, actual, "Failed to evaluate render controller", true, { required: true, audit })).not.toHaveLength(0);
});

test("accepts an idle proxy observer when the recording has no custom controllers", () => {
  const vanilla = { ...expected, customActorIdentifiers: [] };
  const audit = { schema: 1, transformed: false, identifiers: {}, failures: [] };
  expect(verifyRendering(vanilla, actual, "", true, { required: true, audit })).toEqual([]);
  expect(verifyRendering(vanilla, actual, "", true, { required: true })).not.toHaveLength(0);
  expect(verifyRendering(expected, actual, "", true, { required: true, audit })).not.toHaveLength(0);
});


test("live transfers keep later disconnects and packet failures visible", () => {
  const transfer = "[Render thread/WARN]: Client disconnected with reason: Transferred to another server\n";
  expect(clientSessionFailed(transfer)).toBeTrue();
  expect(clientSessionFailed(transfer, true)).toBeFalse();
  for (const failure of [
    "Client disconnected with reason: Connection closed",
    "Failed to handle packet",
    "ReadTimeoutException",
    "handlerAdded() has thrown",
  ]) {
    expect(clientSessionFailed(transfer + failure, true)).toBeTrue();
    expect(clientSessionFailed(failure + "\n" + transfer, true)).toBeTrue();
  }
  expect(clientSessionFailed(transfer.trimEnd() + ": unexpected", true)).toBeTrue();
});

test("connection failures terminate capture even before gameplay or transfer", () => {
  const connectionError = "[20:04:19] [Server Connector #1/ERROR]: Couldn't connect to server\n";
  for (const allowTransfers of [false, true]) {
    expect(clientSessionFailed(connectionError, allowTransfers)).toBeTrue();
    expect(clientSessionFailed(connectionError.replaceAll("\n", "\r\n"), allowTransfers)).toBeTrue();
    expect(clientSessionFailed("[20:04:19] [Render thread/INFO]: [CHAT] Couldn't connect to server\n", allowTransfers)).toBeFalse();
  }
});

test("a native transfer keeps the recorder open for the reconnect but a later close ends it", () => {
  const redirected = "Native transfer redirected through the recorder\nStackAnvil native capture connection closed\n";
  expect(nativeSessionEnded(redirected)).toBeTrue();
  expect(nativeSessionEnded(redirected, true)).toBeFalse();
  expect(nativeSessionEnded(redirected + "StackAnvil native capture connection closed\n", true)).toBeTrue();
  expect(nativeSessionEnded("Native connection failed: IllegalStateException\n", true)).toBeTrue();
});

test("Java replay keeps pack reloads and failures across midnight in session order", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-rotated-log-"));
  try {
    const path = join(directory, "latest.log");
    await writeFile(join(directory, "2026-12-29-2.log.gz"), gzipSync("Reloading ResourceManager: server/pack\n"));
    await writeFile(join(directory, "2026-12-29-10.log.gz"), gzipSync("Failed to handle packet\n"));
    await writeFile(join(directory, "other.log.gz"), "unrelated");
    await writeFile(path, "New day\n");
    const log = await replayJavaLog(path);
    expect(log).toBe("Reloading ResourceManager: server/pack\nFailed to handle packet\nNew day\n");
    expect(clientSessionFailed(log)).toBe(true);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
