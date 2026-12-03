import { expect, test } from "bun:test";
import { withTestClientOptions } from "../src/client-options.ts";

test("test clients stay silent and keep their frame rate without input", () => {
  expect(
    withTestClientOptions('maxFps:260\ninactivityFpsLimit:"afk"\nsoundCategory_master:1.0\nguiScale:3'),
  ).toBe(
    'maxFps:260\ninactivityFpsLimit:"minimized"\nsoundCategory_master:0.0\nguiScale:3',
  );
  expect(withTestClientOptions("", [["pauseOnLostFocus", "false"]])).toBe(
    'soundCategory_master:0.0\ninactivityFpsLimit:"minimized"\npauseOnLostFocus:false\n',
  );
});
