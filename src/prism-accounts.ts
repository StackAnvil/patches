import { readFile, writeFile } from "node:fs/promises";
import { Schema } from "effect";
import { parseJson } from "./guards.ts";

const Accounts = Schema.Struct({
  accounts: Schema.Array(
    Schema.Struct({ type: Schema.String, active: Schema.optionalKey(Schema.Boolean) }),
  ),
});

export function prismAccountBackup(name: string): boolean {
  return name.startsWith("accounts.json.") || name === "accounts.json~";
}

/** Always read the primary launcher at run creation. Never import a previous test's login. */
export async function copyPrismAccounts(source: string, destination: string): Promise<void> {
  const text = await readFile(source, "utf8");
  let data;
  try {
    data = parseJson(Accounts, text);
  } catch {
    // Schema diagnostics can include account data.
    throw new Error("Cannot read the main Prism account list.");
  }
  const selected = data.accounts.filter((account) => account.active);
  if (selected.length !== 1)
    throw new Error("Select one default account in the main Prism Launcher before running tests.");
  // Prism can refresh inactive Microsoft accounts too. Offline profiles still need the
  // launcher's ownership checks, so preserve the original list when one is selected.
  const contents =
    selected[0]?.type === "MSA" ? JSON.stringify({ ...data, accounts: selected }) : text;
  await writeFile(destination, contents, { flag: "wx", mode: 0o600 });
}
