import { expect, test } from "bun:test";
import {
  acceptNativeTrust,
  revealNativeTitle,
  scrollToNativeAddServer,
  withoutNativeRecordingServers,
} from "../src/replay/native-menu.ts";

const button = [198, 198, 198];
const dialog = [9, 9, 9];
const noWait = async () => {};

test("a clear title screen gets no Escape, which would open the exit prompt", async () => {
  let escapes = 0;
  await revealNativeTitle(
    async () => button,
    async () => void escapes++,
    noWait,
  );
  expect(escapes).toBe(0);
});

test("a title screen with the green Play button counts as clear", async () => {
  let escapes = 0;
  await revealNativeTitle(
    async () => [33, 131, 6],
    async () => void escapes++,
    noWait,
  );
  expect(escapes).toBe(0);
  await expect(
    revealNativeTitle(
      async () => [16, 65, 3],
      async () => {},
      noWait,
    ),
  ).rejects.toThrow("native-title-blocked.png");
});

test("startup promotions are closed with Escape until Play shows", async () => {
  const screens = [dialog, dialog, button];
  let escapes = 0;
  await revealNativeTitle(
    async () => screens[escapes] ?? button,
    async () => void escapes++,
    noWait,
  );
  expect(escapes).toBe(2);
  await expect(
    revealNativeTitle(
      async () => dialog,
      async () => {},
      noWait,
    ),
  ).rejects.toThrow("native-title-blocked.png");
});

// Bottom rows at 1280 x 720, measured from screenshots: before 1.26.60.5, and two runs since.
// Labels cross the buttons between top and bottom, and the y of My servers ends in a gap.
interface Row {
  add: number[];
  servers: number[];
  top: number;
  bottom: number;
}
const olderRow: Row = {
  add: [0.553, 0.74],
  servers: [0.748, 0.886],
  top: 0.909,
  bottom: 0.96,
};
const currentRows: Row[] = [
  { add: [0.577, 0.757], servers: [0.77, 0.904], top: 0.909, bottom: 0.96 },
  { add: [0.557, 0.738], servers: [0.751, 0.884], top: 0.916, bottom: 0.965 },
];
const inside = (x: number, [from, to]: number[]) => x >= from! && x <= to!;
const bottomRow =
  ({ add, servers, top, bottom }: Row) =>
  async (x: number, y: number) => {
    if (y < top || y > bottom || !(inside(x, add) || inside(x, servers)))
      return [36, 22, 9];
    const label = y >= top + 0.016 && y <= top + 0.042;
    return label &&
      (inside(x, [add[0]! + 0.05, add[1]! - 0.05]) ||
        inside(x, [servers[0]! + 0.04, servers[0]! + 0.045]))
      ? [56, 56, 57]
      : [208, 209, 212];
  };

test("Add server is found in the older and both 1.26.60.5 bottom rows", async () => {
  for (const row of [olderRow, ...currentRows]) {
    const button = await scrollToNativeAddServer(
      bottomRow(row),
      async () => {},
      noWait,
    );
    expect(button.x).toBeGreaterThan(row.add[0]! + 0.02);
    expect(button.x).toBeLessThan(row.add[1]! - 0.02);
    expect(button.y).toBeGreaterThan(row.top);
    expect(button.y).toBeLessThan(row.bottom);
  }
});

test("Add server is clicked only after both bottom buttons scroll into view", async () => {
  // A light thumbnail or one button alone is not the bottom row.
  const frames = [
    async () => dialog,
    async (x: number) => (x >= 0.5 && x <= 0.7 ? button : dialog),
    bottomRow({ ...currentRows[0]!, servers: [2, 2] }),
    bottomRow(currentRows[0]!),
  ];
  let presses = 0;
  await scrollToNativeAddServer(
    async (x, y) => frames[presses]!(x, y),
    async () => void presses++,
    noWait,
  );
  expect(presses).toBe(3);
  await expect(
    scrollToNativeAddServer(
      async () => dialog,
      async () => {},
      noWait,
    ),
  ).rejects.toThrow("Add server");
});

test("the trust prompt is accepted when it appears after loading, and never on other screens", async () => {
  const loading = (y: number) => (y > 0.65 ? [20, 18, 15] : [198, 198, 198]);
  const prompt = (y: number) => (y > 0.65 ? [30, 130, 30] : [198, 198, 198]);
  // A light logo or sky above the dialog must not count as the prompt.
  let seconds = 0;
  let accepted = 0;
  expect(
    await acceptNativeTrust(
      async (_x, y) => (seconds < 10 ? loading(y) : prompt(y)),
      async () => void accepted++,
      async () => void seconds++,
    ),
  ).toBe(true);
  expect([seconds, accepted]).toEqual([10, 1]);
  const failed = (y: number) => (y > 0.65 ? [49, 50, 51] : [49, 50, 51]);
  expect(
    await acceptNativeTrust(
      async (_x, y) => failed(y),
      async () => void accepted++,
      noWait,
      5,
    ),
  ).toBe(false);
  expect(accepted).toBe(1);
});

test("earlier recording rows leave the native server list so a reused port can be added", () => {
  const list = [
    "1:Linesia:play.example.net:19132:1795041610",
    "2:stackanvil-native-recording:127.0.0.1:34323:1795793535",
    "3:local:127.0.0.1:19182:1795041611",
    "4:stackanvil-native-recording:127.0.0.1:38925:1795952057",
    "",
  ].join("\n");
  expect(withoutNativeRecordingServers(list)).toBe(
    "1:Linesia:play.example.net:19132:1795041610\n2:local:127.0.0.1:19182:1795041611\n",
  );
});
