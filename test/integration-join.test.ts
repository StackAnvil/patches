import { expect, test } from "bun:test";
import { connectionFailure, joinedPlayer, proxyReadyForPacks, waitForJoin } from "../src/integration/join.ts";

test("pack readiness reports a NetherNet rejection before StartGame", () => {
  const kick = "[PROXY KICK] Connect failed: ConnectException";
  const cause = "Signaling connection failed: NetherNet capability check returned HTTP 404";
  expect(() => proxyReadyForPacks("java-bedrock", `${kick}\n${cause}\n`)).toThrow(
    "NetherNet capability check returned HTTP 404",
  );
  expect(proxyReadyForPacks("java-geyser", "Resource packs loaded")).toBe(false);
  expect(proxyReadyForPacks("java-geyser", "Server feature version: *")).toBe(true);
});

test("join parser requires a completed player spawn", () => {
  expect(joinedPlayer("java-java", "AlexProgrammerDE joined the game")).toBe("AlexProgrammerDE");
  expect(joinedPlayer("java-bedrock", "Player connected: AlexProgrammerDE")).toBeUndefined();
  expect(joinedPlayer("bedrock-bedrock", "Player Spawned: AlexProgrammerDE xuid: 123")).toBe("AlexProgrammerDE");
  expect(joinedPlayer("bedrock-bedrock", "Player Spawned: Bedrock Tester xuid: 123")).toBe("Bedrock Tester");
});

test("disconnect matching compares the whole player field from each backend log", () => {
  expect(
    connectionFailure("java-java", "Alex", "[12:00:01 INFO]: NotAlex lost connection: Disconnected"),
  ).toBeUndefined();
  expect(
    connectionFailure(
      "bedrock-bedrock",
      "Player (2)",
      "Player Spawned: Player (2) xuid: 123\nPlayer disconnected: Player (2), xuid: 123",
    ),
  ).toBeDefined();
  expect(
    connectionFailure(
      "bedrock-bedrock",
      "Player",
      "[2026-12-02 10:37:19:763 INFO] Player disconnected: Player, xuid: , pfid: ",
    ),
  ).toBe("Player disconnected on bedrock-bedrock.");
  expect(
    connectionFailure("bedrock-bedrock", "Player", "Player disconnected: Player (2), xuid: 123"),
  ).toBeUndefined();
});

test("disconnect matching requires the lost connection marker to end with a colon", () => {
  expect(
    connectionFailure("java-java", "Alex", "[12:00:01 INFO]: Alex lost connectionless"),
  ).toBeUndefined();
  expect(
    connectionFailure("java-java", "Alex", "[12:00:01 INFO]: Alex lost connection: Disconnected"),
  ).toBe("Alex disconnected on java-java.");
});

test("a crash after joining fails the stability check", async () => {
  let polls = 0;
  let joined = false;
  await expect(waitForJoin({
    route: "java-java", timeoutMs: 1000, dwellMs: 100, pollMs: 1,
    serverLog: async () => "AlexProgrammerDE joined the game",
    clientLog: async () => ++polls > 1 ? "ClassCastException: renderer state" : "",
    clientAlive: () => true,
    onJoin: () => { joined = true; },
  })).rejects.toThrow();
  expect(joined).toBe(true);
});

test("a Bedrock disconnect before the dwell period fails", async () => {
  let polls = 0;
  let joined = false;
  await expect(waitForJoin({
    route: "bedrock-bedrock", timeoutMs: 1000, dwellMs: 100, pollMs: 1,
    serverLog: async () => ++polls > 1
      ? "Player Spawned: AlexProgrammerDE xuid: 123\nPlayer disconnected: AlexProgrammerDE"
      : "Player Spawned: AlexProgrammerDE xuid: 123",
    clientLog: async () => "", clientAlive: () => true,
    onJoin: () => { joined = true; },
  })).rejects.toThrow();
  expect(joined).toBe(true);
});

test("Java 26.3 system chat resolves the player for callbacks and disconnect checks", async () => {
  let polls = 0;
  let player: string | undefined;
  const joined = "[06:10:50] [Server thread/INFO]: System chat: Tester joined the game";
  await expect(waitForJoin({
    route: "java-java", timeoutMs: 1000, dwellMs: 100, pollMs: 1,
    serverLog: async () => ++polls > 1 ? `${joined}\n[06:10:51] [Server thread/INFO]: Tester lost connection: Disconnected` : joined,
    clientLog: async () => "", clientAlive: () => true,
    onJoin: (name) => { player = name; },
  })).rejects.toThrow();
  expect(player).toBe("Tester");
});

test("a proxy disconnect during pack negotiation fails before the join timeout", async () => {
  await expect(waitForJoin({
    route: "java-bedrock", timeoutMs: 1000, dwellMs: 100, pollMs: 1,
    serverLog: async () => "Player connected: AlexProgrammerDE",
    clientLog: async () => "", connectionLog: async () => "[SERVER DISCONNECT] Packet violation warning: PacketMalformed",
    clientAlive: () => true,
  })).rejects.toThrow("PacketMalformed");
});
