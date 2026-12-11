import type { Setup } from "./releases";

export interface SetupGuide {
  id: Setup;
  name: string;
  short: string;
  /** What the client becomes in the connection scene. */
  client: string;
  title: string;
  description: string;
  guideHash: string;
  steps: (minecraft?: string) => string[];
}

export const setupGuides: Record<Setup, SetupGuide> = {
  proxy: {
    id: "proxy",
    name: "ViaProxy",
    short: "Your regular Java client",
    client: "Your Java client",
    title: "Your regular client. One proxy.",
    description:
      "Run the StackAnvil ViaProxy JAR beside Minecraft when you cannot install client mods. Your Java client connects to ViaProxy, which connects to the Bedrock server. The in-game Bedrock Friends, Realms, and LAN menus need a Fabric setup.",
    guideHash: "use-viaproxy",
    steps: () => [
      "Put the JAR in its own folder and run it.",
      "Enter the Bedrock server address, choose the server's Bedrock version, and select Start.",
      "In Java Edition, open Multiplayer and join the address that ViaProxy shows.",
    ],
  },
  fabric: {
    id: "fabric",
    name: "Fabric mods",
    short: "Two mods or a modpack",
    client: "Your Fabric client",
    title: "Two matching mods, or one modpack.",
    description:
      "Put ViaFabricPlus and the Bedrock add-on from the same StackAnvil release in your Fabric client. Or import the client modpack, which has both mods and sets up Minecraft and Fabric Loader for you.",
    guideHash: "use-viafabricplus-and-the-bedrock-add-on",
    steps: (minecraft) => [
      `Install Fabric Loader for Minecraft${minecraft ? ` ${minecraft}` : " Java Edition"} and put both JARs in its mods folder. Or import the modpack into your launcher.`,
      "Launch the game and sign in with your Java Edition account.",
      "In Multiplayer, add the Bedrock server and set its ViaFabricPlus version to Bedrock.",
    ],
  },
};

export const setupOrder = ["fabric", "proxy"] as const satisfies readonly Setup[];

/** The setup most players should start with. */
export const defaultSetup: Setup = "fabric";

/**
 * Formats a size the way GitHub shows release assets: 1024-based units
 * labeled KB, MB, or GB, with three significant digits.
 */
export function formatSize(bytes: number) {
  const units = ["bytes", "KB", "MB", "GB"] as const;
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit += 1;
  }
  return `${Number(value.toPrecision(3))} ${units[unit]}`;
}
