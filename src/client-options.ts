/**
 * Options that every Java client started by StackAnvil tooling gets.
 * Lab and test clients stay silent. Java caps an AFK window at 30 FPS after a minute without input; scripted runs
 * and headless profiling often send none, so that cap would replace the measured frame rate.
 */
const testClientDefaults = [
  ["soundCategory_master", "0.0"],
  ["inactivityFpsLimit", '"minimized"'],
] as const;

/** Sets each option line in a Java options.txt, replacing an existing line or appending a missing one. */
export function withTestClientOptions(
  options: string,
  extra: readonly (readonly [string, string])[] = [],
): string {
  let result = options;
  for (const [key, value] of [...testClientDefaults, ...extra]) {
    const line = new RegExp(`^${key}:.*$`, "mu");
    result = line.test(result)
      ? result.replace(line, `${key}:${value}`)
      : `${result}${result.endsWith("\n") || !result ? "" : "\n"}${key}:${value}\n`;
  }
  return result;
}
