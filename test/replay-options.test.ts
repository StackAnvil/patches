import { expect, test } from "bun:test";
import { requireSessionOptions } from "../src/replay/options.ts";
import { fixtureTimelineSeconds } from "../src/replay/cli.ts";

test("accepts the documented recording and replay options", () => {
  for (const args of [
    ["--target", "play.example.org:19132", "--client", "addon", "--seconds", "240"],
    ["--client", "native", "--native-ice-address", "192.168.1.20", "--account", "/a/bedrock.json"],
    ["--client", "proxy", "--transport-only", "--shaders", "--gui-scale", "2"],
    ["--allow-hive", "--allow-transfers", "--native-manual-connect", "--native-home", "/b"],
    ["--modpack", "--software-rendering", "--in-band-packs"],
    ["--client", "native", "--latency-ms", "75", "--loss-percent", "10"],
    [],
  ])
    expect(() => {
      requireSessionOptions(args);
    }).not.toThrow();
});

test("rejects a misspelled option instead of running a plain session", () => {
  expect(() => {
    requireSessionOptions(["--shader", "--seconds", "150"]);
  }).toThrow("Unknown server-replay option: --shader");
  expect(() => {
    requireSessionOptions(["--seconds=150"]);
  }).toThrow("Unknown server-replay option: --seconds=150");
  expect(() => {
    requireSessionOptions(["--seconds", "150", "extra"]);
  }).toThrow("Unknown server-replay option: extra");
});

test("rejects a missing value instead of consuming the next option or a default", () => {
  expect(() => {
    requireSessionOptions(["--seconds"]);
  }).toThrow("--seconds requires a value.");
  expect(() => {
    requireSessionOptions(["--client", "--shaders"]);
  }).toThrow("--client requires a value.");
});

test("rejects a repeated option whose later value would be ignored", () => {
  expect(() => {
    requireSessionOptions(["--seconds", "30", "--seconds", "200"]);
  }).toThrow("Repeated server-replay option: --seconds");
});

test("clamps a long fixture default window to the replay limit", () => {
  expect(fixtureTimelineSeconds(1_150, undefined, 1_200)).toBe(1_200);
  expect(fixtureTimelineSeconds(1_200, undefined, 1_200)).toBe(1_200);
});

test("rejects a fixture timeline beyond the replay limit instead of demanding an invalid --seconds", () => {
  expect(() => fixtureTimelineSeconds(1_201, undefined, 1_200)).toThrow(
    "form fixture timeline exceeds the replay limit of 1200 seconds",
  );
  expect(() => fixtureTimelineSeconds(1_201, "1200", 1_200)).toThrow(
    "form fixture timeline exceeds the replay limit of 1200 seconds",
  );
});
