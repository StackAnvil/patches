const valueOptions = new Set([
  "--account",
  "--client",
  "--gui-scale",
  "--latency-ms",
  "--loss-percent",
  "--native-home",
  "--native-ice-address",
  "--pack-cache",
  "--seconds",
  "--target",
]);
const flagOptions = new Set([
  "--allow-hive",
  "--allow-transfers",
  "--in-band-packs",
  "--modpack",
  "--native-manual-connect",
  "--profile",
  "--shaders",
  "--software-rendering",
  "--transport-only",
]);

/** A misspelled, repeated, or incomplete option must not silently run a different session. */
export function requireSessionOptions(args: readonly string[]): void {
  const seen = new Set<string>();
  for (let index = 0; index < args.length; index++) {
    const name = args[index] ?? "";
    if (!valueOptions.has(name) && !flagOptions.has(name))
      throw new Error(`Unknown server-replay option: ${name}`);
    if (seen.has(name)) throw new Error(`Repeated server-replay option: ${name}`);
    seen.add(name);
    if (flagOptions.has(name)) continue;
    const value = args[index + 1];
    if (value === undefined || value.startsWith("--")) throw new Error(`${name} requires a value.`);
    index++;
  }
}
